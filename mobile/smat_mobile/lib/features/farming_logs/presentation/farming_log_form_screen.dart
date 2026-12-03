import 'dart:io';

import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'package:uuid/uuid.dart';

import '../../pesticide/data/pesticide_options.dart';
import '../../pesticide/models/pesticide_application_model.dart';
import '../data/farming_log_photo_model.dart';
import '../data/farming_log_photo_storage.dart';

import '../../../core/security/token_storage.dart';
import '../data/farming_log_local_repository.dart';
import '../data/farming_log_model.dart';

import '../data/farming_log_location_model.dart';
import '../service/farming_log_location_service.dart';

class FarmingLogFormScreen extends StatefulWidget {
  final Session session;
  final Map<String, dynamic> plot;
  final FarmingLogLocalRepository repository;

  //

  final int plantingId;
  final int productionCycleId;

  const FarmingLogFormScreen({
    super.key,
    required this.session,
    required this.plot,
    required this.repository,
    required this.plantingId,
    required this.productionCycleId,
  });

  @override
  State<FarmingLogFormScreen> createState() => _FarmingLogFormScreenState();
}

class _FarmingLogFormScreenState extends State<FarmingLogFormScreen> {
  final formKey = GlobalKey<FormState>();

  final notesController = TextEditingController();
  final ImagePicker _imagePicker = ImagePicker();

  final FarmingLogPhotoStorage _photoStorage = FarmingLogPhotoStorage();

  final List<XFile> _selectedPhotos = [];

  final _productNameController = TextEditingController();
  final _phiDaysController = TextEditingController();
  final _pesticideNotesController = TextEditingController();
  final _quantityController = TextEditingController();

  String? _selectedProduct;
  String? _selectedUnit;
  String? _selectedSource;

  static const _unknownPhi = -1;
  static const _customPhi = -2;
  int _selectedPhi = _unknownPhi;

  bool _showPesticideNotes = false;

  bool pickingPhoto = false;

  String activityType = 'WATERING';
  DateTime activityDate = DateTime.now();
  bool saving = false;

  // Dịch vụ vị trí
  final FarmingLogLocationService _locationService =
      FarmingLogLocationService();

  GpsReading? _gpsReading;

  bool _loadingGps = false;

  String? _gpsMessage;

  final activities = const {
    'WATERING': 'Tưới nước',
    'FERTILIZING': 'Bón phân',
    'SPRAYING': 'Phun thuốc',
    'WEEDING': 'Làm cỏ',
    'PRUNING': 'Tỉa cành',
    'OTHER': 'Công việc khác',
  };

  String formatDate(DateTime date) {
    return '${date.year.toString().padLeft(4, '0')}-'
        '${date.month.toString().padLeft(2, '0')}-'
        '${date.day.toString().padLeft(2, '0')}';
  }

  Future<void> captureGps() async {
    if (_loadingGps || saving || pickingPhoto) return;

    setState(() {
      _loadingGps = true;
      _gpsMessage = null;

      // Không dùng lại GPS cũ nếu lần
      // lấy mới thất bại.
      _gpsReading = null;
    });

    try {
      final reading = await _locationService.getCurrentLocation();

      if (!mounted) return;

      setState(() {
        _gpsReading = reading;
        _gpsMessage = 'Đã lấy vị trí thành công';
      });
    } on GpsException catch (error) {
      if (!mounted) return;

      setState(() {
        _gpsMessage = error.message;
      });
    } catch (error) {
      if (!mounted) return;

      setState(() {
        _gpsMessage = 'Không lấy được GPS: $error';
      });
    } finally {
      if (mounted) {
        setState(() {
          _loadingGps = false;
        });
      }
    }
  }

  // Chọn ảnh từ camera hoặc thư viện
  Future<void> pickPhoto(ImageSource source) async {
    if (saving || pickingPhoto || _loadingGps) return;
    if (_selectedPhotos.length >= 3) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Tối đa 3 ảnh cho một nhật ký')),
      );
      return;
    }

    setState(() => pickingPhoto = true);
    try {
      final photo = await _imagePicker.pickImage(
        source: source,
        imageQuality: 75,
        maxWidth: 1600,
      );

      // Farmer nhấn Back trong camera.
      if (photo == null) return;

      if (!mounted) return;

      setState(() {
        _selectedPhotos.add(photo);
      });
    } catch (error) {
      if (!mounted) return;

      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text('Không lấy được ảnh: $error')));
    } finally {
      if (mounted) setState(() => pickingPhoto = false);
    }
  }

  // Chọn ngày thực hiện công việc
  Future<void> selectDate() async {
    final picked = await showDatePicker(
      context: context,
      initialDate: activityDate,
      firstDate: DateTime(2020),
      lastDate: DateTime.now(),
    );

    if (mounted && picked != null) {
      setState(() => activityDate = picked);
    }
  }

  String? _optionalText(TextEditingController controller) {
    final text = controller.text.trim();
    return text.isEmpty ? null : text;
  }

  String? get _appliedDose =>
      _optionalText(_quantityController)?.replaceAll(',', '.');

  Future<void> saveLog() async {
    if (saving || pickingPhoto || _loadingGps) return;
    if (!formKey.currentState!.validate()) return;

    final organizationId = widget.plot['organizationId'] as int;
    final plotId = widget.plot['plotId'] as int;

    final log = FarmingLogModel(
      localId: const Uuid().v4(),
      userId: widget.session.userId,
      organizationId: organizationId,
      plotId: plotId,
      plantingId: widget.plantingId,
      productionCycleId: widget.productionCycleId,
      activityType: activityType,
      activityDate: formatDate(activityDate),
      notes: notesController.text.trim().isEmpty
          ? null
          : notesController.text.trim(),
      clientCreatedAt: DateTime.now().toUtc().toIso8601String(),
    );

    final pesticideApplications = <PesticideApplicationModel>[];
    if (log.activityType == 'SPRAYING') {
      final phiDays = switch (_selectedPhi) {
        _unknownPhi => null,
        _customPhi => int.parse(_phiDaysController.text.trim()),
        _ => _selectedPhi,
      };
      pesticideApplications.add(
        PesticideApplicationModel(
          localApplicationId: const Uuid().v4(),
          farmingLogLocalId: log.localId,
          userId: log.userId,
          productName: _selectedProduct == PesticideOptions.other
              ? _productNameController.text.trim()
              : _selectedProduct!,
          appliedDose: _appliedDose,
          doseUnit: _selectedUnit,
          phiDays: phiDays,
          sourceReference: phiDays == null ? null : _selectedSource,
          notes: _optionalText(_pesticideNotesController),
        ),
      );
    }

    setState(() => saving = true);

    final photos = <FarmingLogPhotoModel>[];
    try {
      final reading = _gpsReading;
      final location = reading == null
          ? null
          : FarmingLogLocationModel(
              farmingLogLocalId: log.localId,
              userId: log.userId,
              latitude: reading.latitude,
              longitude: reading.longitude,
              accuracyMeters: reading.accuracyMeters,
              capturedAt: reading.capturedAt,
            );
      if (_selectedPhotos.isEmpty &&
          location == null &&
          pesticideApplications.isEmpty) {
        await widget.repository.createLog(log);
      } else {
        for (final source in _selectedPhotos) {
          final path = await _photoStorage.savePhoto(source);
          photos.add(
            FarmingLogPhotoModel(
              localPhotoId: const Uuid().v4(),
              farmingLogLocalId: log.localId,
              userId: log.userId,
              localPath: path,
              createdAt: DateTime.now().toUtc().toIso8601String(),
            ),
          );
        }
        await widget.repository.createLogWithPhotos(
          log: log,
          photos: photos,
          location: location,
          pesticideApplications: pesticideApplications,
        );
      }
    } catch (error) {
      for (final photo in photos) {
        try {
          await _photoStorage.deletePhoto(photo.localPath);
        } catch (_) {
          // Keep the save error even if cleanup fails.
        }
      }
      if (!mounted) return;
      setState(() => saving = false);
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text('Không thể lưu nhật ký: $error')));
      return;
    }
    if (!mounted) return;
    setState(() => saving = false);

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text('Đã lưu offline nhật ký và ${photos.length} ảnh.'),
      ),
    );
    Navigator.pop(context, true);
  }

  @override
  void dispose() {
    notesController.dispose();
    _productNameController.dispose();
    _quantityController.dispose();
    _phiDaysController.dispose();
    _pesticideNotesController.dispose();
    super.dispose();
  }

  List<Widget> _pesticideFields() {
    return [
      Text(
        'Thông tin thuốc BVTV',
        style: Theme.of(context).textTheme.titleLarge,
      ),
      const SizedBox(height: 12),
      DropdownButtonFormField<String>(
        initialValue: _selectedProduct,
        isExpanded: true,
        decoration: const InputDecoration(
          labelText: 'Chọn thuốc đã sử dụng',
          border: OutlineInputBorder(),
        ),
        items: [
          for (final product in PesticideOptions.products)
            DropdownMenuItem(value: product, child: Text(product)),
          const DropdownMenuItem(
            value: PesticideOptions.other,
            child: Text('Thuốc khác'),
          ),
        ],
        onChanged: saving
            ? null
            : (value) => setState(() => _selectedProduct = value),
        validator: (value) => value == null ? 'Vui lòng chọn thuốc' : null,
      ),
      if (_selectedProduct == PesticideOptions.other) ...[
        const SizedBox(height: 12),
        TextFormField(
          controller: _productNameController,
          enabled: !saving,
          maxLength: 200,
          decoration: const InputDecoration(
            labelText: 'Tên thuốc trên bao bì',
            border: OutlineInputBorder(),
          ),
          validator: (value) =>
              (value ?? '').trim().isEmpty ? 'Vui lòng nhập tên thuốc' : null,
        ),
      ],
      const SizedBox(height: 12),
      TextFormField(
        controller: _quantityController,
        enabled: !saving,
        keyboardType: const TextInputType.numberWithOptions(decimal: true),
        decoration: const InputDecoration(
          labelText: 'Số lượng đã sử dụng',
          border: OutlineInputBorder(),
        ),
        validator: (_) {
          final dose = _appliedDose;
          if (dose == null ||
              !RegExp(r'^[0-9]{1,10}(\.[0-9]{1,4})?$').hasMatch(dose) ||
              double.parse(dose) <= 0) {
            return 'Nhập số dương, tối đa 10 chữ số nguyên và 4 số lẻ';
          }
          return null;
        },
      ),
      const SizedBox(height: 12),
      FormField<String>(
        initialValue: _selectedUnit,
        validator: (value) =>
            value == null ? 'Vui lòng chọn đơn vị tính' : null,
        builder: (field) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Chọn đơn vị'),
            Wrap(
              spacing: 8,
              children: [
                for (final unit in PesticideOptions.units)
                  ChoiceChip(
                    label: Text(unit),
                    selected: field.value == unit,
                    onSelected: saving
                        ? null
                        : (selected) {
                            _selectedUnit = selected ? unit : null;
                            field.didChange(_selectedUnit);
                          },
                  ),
              ],
            ),
            if (field.hasError)
              Text(
                field.errorText!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
          ],
        ),
      ),
      const SizedBox(height: 12),
      const Text('Thời gian cách ly (PHI)'),
      Wrap(
        spacing: 8,
        children: [
          for (final days in [
            ...PesticideOptions.phiOptions,
            _customPhi,
            _unknownPhi,
          ])
            ChoiceChip(
              label: Text(switch (days) {
                _customPhi => 'Khác',
                _unknownPhi => 'Chưa biết',
                _ => '$days ngày',
              }),
              selected: _selectedPhi == days,
              onSelected: saving
                  ? null
                  : (_) => setState(() {
                      _selectedPhi = days;
                      if (days == _unknownPhi) _selectedSource = null;
                    }),
            ),
        ],
      ),
      if (_selectedPhi == _customPhi) ...[
        const SizedBox(height: 12),
        TextFormField(
          controller: _phiDaysController,
          enabled: !saving,
          keyboardType: TextInputType.number,
          decoration: const InputDecoration(
            labelText: 'Số ngày cách ly',
            border: OutlineInputBorder(),
          ),
          validator: (value) {
            final text = (value ?? '').trim();
            final days = int.tryParse(text);
            if (!RegExp(r'^[0-9]+$').hasMatch(text) ||
                days == null ||
                days > 2147483647) {
              return 'Nhập số ngày nguyên không âm hợp lệ';
            }
            return null;
          },
        ),
      ],
      if (_selectedPhi != _unknownPhi) ...[
        const SizedBox(height: 12),
        DropdownButtonFormField<String>(
          initialValue: _selectedSource,
          isExpanded: true,
          decoration: const InputDecoration(
            labelText: 'Nguồn thông tin PHI',
            border: OutlineInputBorder(),
          ),
          items: [
            for (final source in PesticideOptions.sources)
              DropdownMenuItem(value: source, child: Text(source)),
          ],
          onChanged: saving
              ? null
              : (value) => setState(() => _selectedSource = value),
          validator: (value) =>
              value == null ? 'Vui lòng chọn nguồn thông tin PHI' : null,
        ),
      ],
      Align(
        alignment: Alignment.centerLeft,
        child: TextButton.icon(
          onPressed: saving
              ? null
              : () =>
                    setState(() => _showPesticideNotes = !_showPesticideNotes),
          icon: Icon(_showPesticideNotes ? Icons.remove : Icons.add),
          label: Text(_showPesticideNotes ? 'Ẩn ghi chú' : 'Thêm ghi chú'),
        ),
      ),
      if (_showPesticideNotes)
        TextFormField(
          controller: _pesticideNotesController,
          enabled: !saving,
          maxLines: 3,
          maxLength: 2000,
          decoration: const InputDecoration(
            labelText: 'Ghi chú sử dụng thuốc',
            border: OutlineInputBorder(),
          ),
        ),
      const SizedBox(height: 16),
    ];
  }

  @override
  Widget build(BuildContext context) {
    final photoActionsLocked = saving || pickingPhoto || _loadingGps;
    final reading = _gpsReading;
    return PopScope(
      canPop: !saving,
      child: Scaffold(
        appBar: AppBar(title: const Text('Ghi nhật ký canh tác')),
        body: Form(
          key: formKey,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Card(
                  child: ListTile(
                    leading: const Icon(Icons.grass),
                    title: Text('${widget.plot['plotName']}'),
                    subtitle: Text('Mã Plot: ${widget.plot['plotCode']}'),
                  ),
                ),

                const SizedBox(height: 16),

                const Text(
                  'Thông tin cây trồng',
                  style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
                ),

                const SizedBox(height: 8),

                Card(
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.eco),
                        title: const Text('Planting đã chọn'),
                        subtitle: Text('ID: ${widget.plantingId}'),
                      ),
                      const Divider(height: 1),
                      ListTile(
                        leading: const Icon(Icons.calendar_today),
                        title: const Text('Production Cycle đã chọn'),
                        subtitle: Text('ID: ${widget.productionCycleId}'),
                      ),
                    ],
                  ),
                ),

                const SizedBox(height: 20),

                DropdownButtonFormField<String>(
                  initialValue: activityType,
                  decoration: const InputDecoration(
                    labelText: 'Công việc canh tác',
                    border: OutlineInputBorder(),
                  ),
                  items: activities.entries.map((entry) {
                    return DropdownMenuItem(
                      value: entry.key,
                      child: Text(entry.value),
                    );
                  }).toList(),
                  onChanged: saving
                      ? null
                      : (value) {
                          if (value != null) {
                            setState(() => activityType = value);
                          }
                        },
                ),

                const SizedBox(height: 16),

                if (activityType == 'SPRAYING') ..._pesticideFields(),

                ListTile(
                  leading: const Icon(Icons.calendar_month),
                  title: const Text('Ngày thực hiện'),
                  subtitle: Text(formatDate(activityDate)),
                  trailing: const Icon(Icons.edit_calendar),
                  onTap: selectDate,
                ),

                const SizedBox(height: 16),

                TextFormField(
                  controller: notesController,
                  maxLines: 4,
                  maxLength: 5000,
                  decoration: const InputDecoration(
                    labelText: 'Ghi chú',
                    border: OutlineInputBorder(),
                    hintText: 'Ví dụ: Tưới nước buổi sáng',
                  ),
                ),

                const SizedBox(height: 24),

                OutlinedButton.icon(
                  onPressed: photoActionsLocked ? null : captureGps,
                  icon: const Icon(Icons.my_location),
                  label: Text(
                    _loadingGps ? 'Đang lấy vị trí…' : 'Lấy vị trí GPS',
                  ),
                ),
                if (_gpsMessage != null) Text(_gpsMessage!),
                if (reading != null)
                  Text(
                    '${reading.latitude.toStringAsFixed(6)}, '
                    '${reading.longitude.toStringAsFixed(6)} · '
                    'Sai số ${reading.accuracyMeters.toStringAsFixed(1)} m',
                  ),
                if (reading != null)
                  TextButton(
                    onPressed: photoActionsLocked
                        ? null
                        : () {
                            setState(() {
                              _gpsReading = null;
                              _gpsMessage = null;
                            });
                          },
                    child: const Text('Bỏ vị trí'),
                  ),
                const SizedBox(height: 16),
                const Text('Ảnh minh chứng (tối đa 3)'),
                Wrap(
                  spacing: 8,
                  children: [
                    OutlinedButton.icon(
                      onPressed: photoActionsLocked
                          ? null
                          : () => pickPhoto(ImageSource.camera),
                      icon: const Icon(Icons.camera_alt),
                      label: const Text('Chụp ảnh'),
                    ),
                    OutlinedButton.icon(
                      onPressed: photoActionsLocked
                          ? null
                          : () => pickPhoto(ImageSource.gallery),
                      icon: const Icon(Icons.photo_library),
                      label: const Text('Thư viện'),
                    ),
                  ],
                ),
                for (final (index, photo) in _selectedPhotos.indexed)
                  ListTile(
                    leading: Image.file(
                      File(photo.path),
                      width: 64,
                      height: 56,
                      fit: BoxFit.cover,
                      errorBuilder: (_, _, _) => const Icon(Icons.broken_image),
                    ),
                    title: Text('Ảnh ${index + 1}'),
                    trailing: IconButton(
                      tooltip: 'Bỏ ảnh',
                      onPressed: photoActionsLocked
                          ? null
                          : () =>
                                setState(() => _selectedPhotos.removeAt(index)),
                      icon: const Icon(Icons.close),
                    ),
                  ),
                const SizedBox(height: 24),
                FilledButton.icon(
                  onPressed: photoActionsLocked ? null : saveLog,
                  icon: const Icon(Icons.save),
                  label: Text(saving ? 'Đang lưu...' : 'Lưu offline'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
