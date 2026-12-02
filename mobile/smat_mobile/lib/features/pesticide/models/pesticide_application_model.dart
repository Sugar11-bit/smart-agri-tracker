class PesticideApplicationModel {
  final String localApplicationId;
  final String farmingLogLocalId;
  final int userId;

  final String productName;
  final String? activeIngredient;
  final String? appliedDose;
  final String? doseUnit;
  final int? phiDays;
  final String? sourceReference;
  final String? notes;

  const PesticideApplicationModel({
    required this.localApplicationId,
    required this.farmingLogLocalId,
    required this.userId,
    required this.productName,
    this.activeIngredient,
    this.appliedDose,
    this.doseUnit,
    this.phiDays,
    this.sourceReference,
    this.notes,
  });

  Map<String, Object?> toDatabase() {
    return {
      'local_application_id': localApplicationId,
      'farming_log_local_id': farmingLogLocalId,
      'user_id': userId,
      'product_name': productName,
      'active_ingredient': activeIngredient,
      'applied_dose': appliedDose,
      'dose_unit': doseUnit,
      'phi_days': phiDays,
      'source_reference': sourceReference,
      'notes': notes,
    };
  }

  factory PesticideApplicationModel.fromDatabase(Map<String, Object?> row) {
    return PesticideApplicationModel(
      localApplicationId: row['local_application_id'] as String,
      farmingLogLocalId: row['farming_log_local_id'] as String,
      userId: row['user_id'] as int,
      productName: row['product_name'] as String,
      activeIngredient: row['active_ingredient'] as String?,
      appliedDose: row['applied_dose'] as String?,
      doseUnit: row['dose_unit'] as String?,
      phiDays: row['phi_days'] as int?,
      sourceReference: row['source_reference'] as String?,
      notes: row['notes'] as String?,
    );
  }

  Map<String, dynamic> toRequestJson() {
    return {
      'clientApplicationId': localApplicationId,
      'productName': productName,
      'activeIngredient': activeIngredient,
      'appliedDose': appliedDose,
      'doseUnit': doseUnit,
      'phiDays': phiDays,
      'sourceReference': sourceReference,
      'notes': notes,
    };
  }
}
