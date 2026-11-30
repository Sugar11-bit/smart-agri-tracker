class QcFarmingLogModel {
  final int id;
  final int organizationId;
  final int plotId;
  final int farmerUserId;

  final int? plantingId;
  final int? productionCycleId;

  final String activityType;
  final String activityDate;
  final String? notes;

  final int photoCount;
  final bool hasLocation;

  const QcFarmingLogModel({
    required this.id,
    required this.organizationId,
    required this.plotId,
    required this.farmerUserId,
    this.plantingId,
    this.productionCycleId,
    required this.activityType,
    required this.activityDate,
    this.notes,
    required this.photoCount,
    required this.hasLocation,
  });

  factory QcFarmingLogModel.fromJson(Map<String, dynamic> json) {
    return QcFarmingLogModel(
      id: json['id'] as int,

      organizationId: json['organizationId'] as int,

      plotId: json['plotId'] as int,

      farmerUserId: json['farmerUserId'] as int,

      plantingId: json['plantingId'] as int?,

      productionCycleId: json['productionCycleId'] as int?,

      activityType: json['activityType'] as String,

      activityDate: json['activityDate'] as String,

      notes: json['notes'] as String?,

      photoCount: json['photoCount'] as int,

      hasLocation: json['hasLocation'] as bool,
    );
  }
}
