import '../../../core/network/network_message.dart';
import 'package:flutter/material.dart';
import 'package:uuid/uuid.dart';

import '../data/harvest_batch_repository.dart';
import '../models/harvest_batch_model.dart';
import '../models/harvest_event_model.dart';

class HarvestBatchFormScreen extends StatefulWidget {
  final int productionCycleId;
  final String token;
  final HarvestBatchRepository repository;

  final HarvestBatchModel? existingBatch;

  const HarvestBatchFormScreen({
    super.key,
    required this.productionCycleId,
    required this.token,
    required this.repository,
    this.existingBatch,
  });

  @override
  State<HarvestBatchFormScreen> createState() => _HarvestBatchFormScreenState();
}

class _HarvestBatchFormScreenState extends State<HarvestBatchFormScreen> {
  final _nameController = TextEditingController();

  final _clientBatchId = const Uuid().v4();

  final Set<int> _selectedIds = {};

  List<HarvestEventModel> _events = [];

  bool _loading = true;
  bool _saving = false;
  bool _showName = false;

  String? _error;

  Map<String, dynamic>? _pendingPayload;

  @override
  void initState() {
    super.initState();

    final existing = widget.existingBatch;

    if (existing != null) {
      _nameController.text = existing.batchName;

      _selectedIds.addAll(existing.events.map((event) => event.id));
    }

    _loadEvents();
  }

  Future<void> _loadEvents() async {
    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      final available = await widget.repository.getAvailableEvents(
        token: widget.token,
        productionCycleId: widget.productionCycleId,
      );

      final combined = <int, HarvestEventModel>{};

      for (final event in available) {
        combined[event.id] = event;
      }

      for (final event
          in widget.existingBatch?.events ?? <HarvestEventModel>[]) {
        combined[event.id] = event;
      }

      if (!mounted) return;

      setState(() {
        _events = combined.values.toList();
        _loading = false;
      });
    } catch (error) {
      if (!mounted) return;

      setState(() {
        _error = networkMessage(error);
        _loading = false;
      });
    }
  }

  List<HarvestEventModel> get _selectedEvents {
    return _events.where((event) => _selectedIds.contains(event.id)).toList();
  }

  String? get _selectedProductForm {
    final events = _selectedEvents;

    if (events.isEmpty) return null;

    return events.first.productForm;
  }

  double get _totalQuantity {
    double sum = 0;

    for (final event in _selectedEvents) {
      sum += event.quantityKg;
    }

    return sum;
  }

  void _toggleEvent(HarvestEventModel event) {
    if (_pendingPayload != null || _saving) return;

    setState(() {
      if (_selectedIds.contains(event.id)) {
        _selectedIds.remove(event.id);
      } else if (_selectedProductForm == null ||
          _selectedProductForm == event.productForm) {
        _selectedIds.add(event.id);
      }
    });
  }

  Future<void> _save() async {
    if (_saving || _selectedIds.isEmpty) return;

    final name = _nameController.text.trim();

    if (name.length > 200) {
      ScaffoldMessenger.of(context)
          .showSnackBar(const SnackBar(content: Text('Tên lô quá dài')));

      return;
    }

    final existing = widget.existingBatch;

    _pendingPayload ??= {
      if (existing == null) ...{
        'clientBatchId': _clientBatchId,

        'productionCycleId': widget.productionCycleId,
      } else
        'version': existing.version,

      'batchName': name.isEmpty ? existing?.batchName : name,

      'harvestEventIds': _selectedIds.toList(),
    };

    setState(() {
      _saving = true;
    });

    try {
      final HarvestBatchModel result;

      if (existing == null) {
        result = await widget.repository.create(
          token: widget.token,
          payload: _pendingPayload!,
        );
      } else {
        result = await widget.repository.updateDraft(
          token: widget.token,
          batchId: existing.id,
          payload: _pendingPayload!,
        );
      }

      if (!mounted) return;

      Navigator.of(context).pop(result);
    } catch (error) {
      if (!mounted) return;

      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text('Chưa xác nhận lưu: ${networkMessage(error)}')));
    } finally {
      if (mounted) {
        setState(() {
          _saving = false;
        });
      }
    }
  }

  @override
  void dispose() {
    _nameController.dispose();

    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final locked = _pendingPayload != null;

    return Scaffold(
      appBar: AppBar(
        title: Text(
          widget.existingBatch == null ? 'Tạo lô thu hoạch' : 'Chỉnh sửa lô',
        ),
      ),

      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(_error!),
                  TextButton(
                    onPressed: _loadEvents,
                    child: const Text('Thử lại'),
                  ),
                ],
              ),
            )
          : ListView(
              padding: const EdgeInsets.all(16),

              children: [
                const Text(
                  'Chọn các lần thu hoạch',
                  style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
                ),

                const SizedBox(height: 12),

                if (_events.isEmpty)
                  const Text('Không còn lần thu hoạch khả dụng.'),

                ..._events.map((event) {
                  final selected = _selectedIds.contains(event.id);

                  final enabled =
                      !locked &&
                      (selected ||
                          _selectedProductForm == null ||
                          _selectedProductForm == event.productForm);

                  return Card(
                    child: CheckboxListTile(
                      value: selected,

                      onChanged: enabled ? (_) => _toggleEvent(event) : null,

                      title: Text(
                        '${event.quantityKg} kg',

                        style: const TextStyle(
                          fontSize: 22,
                          fontWeight: FontWeight.bold,
                        ),
                      ),

                      subtitle: Text(
                        '${event.harvestDate} · '
                        '${event.productFormLabel}',
                      ),

                      controlAffinity: ListTileControlAffinity.leading,
                    ),
                  );
                }),

                TextButton.icon(
                  onPressed: locked
                      ? null
                      : () {
                          setState(() {
                            _showName = !_showName;
                          });
                        },

                  icon: const Icon(Icons.edit),

                  label: const Text('Đặt tên lô (không bắt buộc)'),
                ),

                if (_showName)
                  TextField(
                    controller: _nameController,
                    enabled: !locked,
                    maxLength: 200,
                    decoration: const InputDecoration(
                      labelText: 'Tên lô',
                      border: OutlineInputBorder(),
                    ),
                  ),

                const SizedBox(height: 100),
              ],
            ),

      bottomNavigationBar: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(16),

          child: Column(
            mainAxisSize: MainAxisSize.min,

            children: [
              Text(
                'Đã chọn ${_selectedIds.length} lần',
                style: const TextStyle(fontSize: 16),
              ),

              Text(
                '${_totalQuantity.toStringAsFixed(3)} kg',

                style: const TextStyle(
                  fontSize: 28,
                  fontWeight: FontWeight.bold,
                ),
              ),

              const SizedBox(height: 12),

              if (locked && !_saving)
                const Text(
                  'Chưa xác nhận được kết quả. '
                  'Thử gửi lại hoặc tải lại danh sách '
                  'để kiểm tra trước khi tạo mới.',
                ),

              SizedBox(
                width: double.infinity,
                height: 54,

                child: FilledButton(
                  onPressed:
                      _loading ||
                          _error != null ||
                          _saving ||
                          _selectedIds.isEmpty
                      ? null
                      : _save,

                  child: Text(
                    _saving
                        ? 'Đang lưu...'
                        : locked
                        ? 'Thử gửi lại'
                        : 'Lưu lô thu hoạch',
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
