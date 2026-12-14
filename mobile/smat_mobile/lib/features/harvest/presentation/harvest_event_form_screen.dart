import '../../../core/network/network_message.dart';
                         
import 'package:flutter/material.dart';
import 'package:uuid/uuid.dart';

import '../data/harvest_event_repository.dart';

class HarvestEventFormScreen
    extends StatefulWidget {

  final int productionCycleId;
  final String token;
  final HarvestEventRepository repository;

  const HarvestEventFormScreen({
    super.key,
    required this.productionCycleId,
    required this.token,
    required this.repository,
  });

  @override
  State<HarvestEventFormScreen> createState() =>
      _HarvestEventFormScreenState();
}

class _HarvestEventFormScreenState
    extends State<HarvestEventFormScreen> {

  final _formKey = GlobalKey<FormState>();

  final _quantityController =
      TextEditingController();

  final _notesController =
      TextEditingController();

  final _clientHarvestId = const Uuid().v4();

  DateTime _harvestDate = DateTime.now();

  String? _productForm;

  bool _saving = false;
  bool _showNotes = false;

  // Giữ request gốc nếu lần gửi bị gián đoạn.
  Map<String, dynamic>? _pendingPayload;

  String _formatDate(DateTime date) {

    final month =
        date.month.toString().padLeft(2, '0');

    final day =
        date.day.toString().padLeft(2, '0');

    return '${date.year}-$month-$day';
  }

  Future<void> _selectDate() async {

    final selected = await showDatePicker(
      context: context,
      initialDate: _harvestDate,
      firstDate: DateTime(2000),
      lastDate: DateTime.now(),
    );

    if (!mounted || selected == null) return;

    setState(() {
      _harvestDate = selected;
    });
  }

  Future<void> _save() async {

    if (_saving) return;

    if (_pendingPayload == null) {

      if (!_formKey.currentState!.validate()) {
        return;
      }

      if (_productForm == null) {

        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Chọn dạng sản phẩm'),
          ),
        );

        return;
      }

      final quantity = _quantityController.text
          .trim()
          .replaceAll(',', '.');

      final notes = _notesController.text.trim();

      _pendingPayload = {
        'clientHarvestId': _clientHarvestId,

        'productionCycleId':
            widget.productionCycleId,

        'harvestDate':
            _formatDate(_harvestDate),

        'quantityKg': double.parse(quantity),

        'productForm': _productForm,

        'notes': notes.isEmpty ? null : notes,
      };
    }

    setState(() {
      _saving = true;
    });

    try {

      await widget.repository.create(
        token: widget.token,
        payload: _pendingPayload!,
      );

      if (!mounted) return;

      Navigator.of(context).pop(true);

    } catch (error) {

      if (!mounted) return;

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            'Chưa xác nhận lưu: ${networkMessage(error)}',
          ),
        ),
      );

    } finally {

      if (mounted) {
        setState(() {
          _saving = false;
        });
      }
    }
  }

  Widget _formChoice(
    String label,
    String value,
  ) {

    return ChoiceChip(
      label: Text(label),
      selected: _productForm == value,

      onSelected: _pendingPayload != null
          ? null
          : (_) {
              setState(() {
                _productForm = value;
              });
            },
    );
  }

  @override
  void dispose() {

    _quantityController.dispose();
    _notesController.dispose();

    super.dispose();
  }

  @override
  Widget build(BuildContext context) {

    final locked = _pendingPayload != null;

    return Scaffold(

      appBar: AppBar(
        title: const Text('Ghi nhận thu hoạch'),
      ),

      body: Form(
        key: _formKey,

        child: ListView(

          padding: const EdgeInsets.all(16),

          children: [

            const Text(
              'Ngày thu hoạch',
              style: TextStyle(fontSize: 18),
            ),

            OutlinedButton.icon(
              onPressed: locked
                  ? null
                  : _selectDate,

              icon: const Icon(
                Icons.calendar_today,
              ),

              label: Text(
                _formatDate(_harvestDate),
              ),
            ),

            const SizedBox(height: 20),

            TextFormField(

              controller: _quantityController,

              enabled: !locked,

              keyboardType:
                  const TextInputType
                      .numberWithOptions(
                decimal: true,
              ),

              style: const TextStyle(
                fontSize: 24,
              ),

              decoration: const InputDecoration(
                labelText: 'Khối lượng',
                suffixText: 'kg',
                border: OutlineInputBorder(),
              ),

              validator: (value) {

                final text = value
                    ?.trim()
                    .replaceAll(',', '.') ?? '';

                final valid = RegExp(
                  r'^\d{1,11}(\.\d{1,3})?$',
                ).hasMatch(text);

                final number =
                    double.tryParse(text);

                if (!valid ||
                    number == null ||
                    !number.isFinite ||
                    number <= 0) {

                  return 'Khối lượng không hợp lệ';
                }

                return null;
              },
            ),

            const SizedBox(height: 20),

            const Text(
              'Dạng sản phẩm',
              style: TextStyle(fontSize: 18),
            ),

            Wrap(
              spacing: 12,

              children: [
                _formChoice('Tươi', 'FRESH'),
                _formChoice('Khô', 'DRIED'),
                _formChoice('Khác', 'OTHER'),
              ],
            ),

            const SizedBox(height: 16),

            TextButton.icon(

              onPressed: locked
                  ? null
                  : () {
                      setState(() {
                        _showNotes = !_showNotes;
                      });
                    },

              icon: const Icon(Icons.add),

              label: const Text(
                'Ghi chú (không bắt buộc)',
              ),
            ),

            if (_showNotes)

              TextFormField(
                controller: _notesController,
                enabled: !locked,
                maxLines: 3,
                maxLength: 2000,
              ),

            const SizedBox(height: 24),

            if (locked && !_saving)
              const Padding(
                padding: EdgeInsets.only(
                  bottom: 12,
                ),
                child: Text(
                  'Chưa xác nhận được kết quả. '
                  'Thử gửi lại dữ liệu đã nhập.',
                ),
              ),

            SizedBox(
              height: 56,

              child: FilledButton(

                onPressed:
                    _saving ? null : _save,

                child: Text(
                  _saving
                      ? 'Đang lưu...'
                      : locked
                          ? 'Thử gửi lại'
                          : 'Lưu thu hoạch',
                  style: const TextStyle(
                    fontSize: 18,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
