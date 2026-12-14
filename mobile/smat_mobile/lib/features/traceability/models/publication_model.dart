class PublicationModel {
  final int batchId;

  final int publicationId;

  final int publicationVersion;

  final int batchVersion;

  final String status;

  final String publicToken;

  final String traceUrl;

  final String publishedAt;

  const PublicationModel({
    required this.batchId,

    required this.publicationId,

    required this.publicationVersion,

    required this.batchVersion,

    required this.status,

    required this.publicToken,

    required this.traceUrl,

    required this.publishedAt,
  });

  factory PublicationModel.fromJson(Map<String, dynamic> json) {
    return PublicationModel(
      batchId: json['batchId'] as int,

      publicationId: json['publicationId'] as int,

      publicationVersion: json['publicationVersion'] as int,

      batchVersion: json['batchVersion'] as int,

      status: json['status'] as String,

      publicToken: json['publicToken'] as String,

      traceUrl: json['traceUrl'] as String,

      publishedAt: json['publishedAt'] as String,
    );
  }

  bool get isPublished => status == 'PUBLISHED';
}
