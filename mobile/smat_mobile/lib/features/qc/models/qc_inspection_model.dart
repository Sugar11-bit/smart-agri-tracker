class QcInspectionModel {
  final String decision;
  final String phiStatus;
  final String notes;
  final String inspectedAt;

  const QcInspectionModel({
    required this.decision,
    required this.phiStatus,
    required this.notes,
    required this.inspectedAt,
  });

  factory QcInspectionModel.fromJson(Map<String, dynamic> json) =>
      QcInspectionModel(
        decision: json['decision'] as String,
        phiStatus: json['phiStatus'] as String,
        notes: json['notes'] as String,
        inspectedAt: json['inspectedAt'] as String,
      );

  static const decisions = {
    'APPROVED': 'Đã duyệt',
    'REJECTED': 'Không đạt',
    'NEEDS_REVISION': 'Cần bổ sung',
  };

  String get phiLabel => switch (phiStatus) {
    'PASS' => 'Đủ thời gian cách ly',
    'FAIL' => 'Chưa đủ thời gian cách ly',
    _ => 'Chưa xác định',
  };
}
