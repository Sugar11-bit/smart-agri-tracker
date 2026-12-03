class HarvestEventModel {
  final int id;
  final int productionCycleId;

  final String harvestDate;
  final double quantityKg;
  final String productForm;
  final String? notes;

  const HarvestEventModel({
    required this.id,
    required this.productionCycleId,
    required this.harvestDate,
    required this.quantityKg,
    required this.productForm,
    this.notes,
  });

  factory HarvestEventModel.fromJson(Map<String, dynamic> json) {
    return HarvestEventModel(
      id: json['id'] as int,

      productionCycleId: json['productionCycleId'] as int,

      harvestDate: json['harvestDate'] as String,

      quantityKg: (json['quantityKg'] as num).toDouble(),

      productForm: json['productForm'] as String,

      notes: json['notes'] as String?,
    );
  }

  String get productFormLabel {
    switch (productForm) {
      case 'FRESH':
        return 'Tươi';

      case 'DRIED':
        return 'Khô';

      default:
        return 'Khác';
    }
  }
}
