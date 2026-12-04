import 'harvest_event_model.dart';

class HarvestBatchModel {
  final int id;
  final int productionCycleId;

  final String batchCode;
  final String batchName;
  final String productForm;

  final String status;
  final int version;

  final double totalQuantityKg;

  final List<HarvestEventModel> events;

  const HarvestBatchModel({
    required this.id,
    required this.productionCycleId,
    required this.batchCode,
    required this.batchName,
    required this.productForm,
    required this.status,
    required this.version,
    required this.totalQuantityKg,
    required this.events,
  });

  factory HarvestBatchModel.fromJson(Map<String, dynamic> json) {
    return HarvestBatchModel(
      id: json['id'] as int,

      productionCycleId: json['productionCycleId'] as int,

      batchCode: json['batchCode'] as String,

      batchName: json['batchName'] as String,

      productForm: json['productForm'] as String,

      status: json['status'] as String,

      version: json['version'] as int,

      totalQuantityKg: (json['totalQuantityKg'] as num).toDouble(),

      events: (json['events'] as List)
          .map(
            (item) => HarvestEventModel.fromJson(item as Map<String, dynamic>),
          )
          .toList(),
    );
  }

  bool get canEdit => status == 'DRAFT' || status == 'NEEDS_REVISION';

  bool get canSubmit => canEdit;

  String get statusLabel {
    switch (status) {
      case 'DRAFT':
        return 'Bản nháp';

      case 'SUBMITTED':
        return 'Chờ kiểm định';

      case 'APPROVED':
        return 'Đã duyệt';

      case 'REJECTED':
        return 'Không đạt';

      case 'NEEDS_REVISION':
        return 'Cần bổ sung';

      case 'PUBLISHED':
        return 'Đã công bố';

      default:
        return status;
    }
  }
}
