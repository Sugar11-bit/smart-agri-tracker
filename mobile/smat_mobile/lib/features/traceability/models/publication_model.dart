class PublicationModel {
  final int batchId;
  final int publicationVersion;
  final int batchVersion;
  final String status;
  final String traceUrl;

  const PublicationModel({
    required this.batchId,
    required this.publicationVersion,
    required this.batchVersion,
    required this.status,
    required this.traceUrl,
  });

  factory PublicationModel.fromJson(Map<String, dynamic> json) =>
      PublicationModel(
        batchId: json['batchId'] as int,
        publicationVersion: json['publicationVersion'] as int,
        batchVersion: json['batchVersion'] as int,
        status: json['status'] as String,
        traceUrl: json['traceUrl'] as String,
      );

  bool get isPublished => status == 'PUBLISHED';
}
