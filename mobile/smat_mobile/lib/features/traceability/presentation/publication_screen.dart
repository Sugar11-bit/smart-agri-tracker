import '../../../core/network/network_message.dart';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../data/publication_repository.dart';
import '../models/publication_model.dart';

class PublicationScreen extends StatefulWidget {
  final int batchId;

  final int batchVersion;

  final String batchStatus;

  final String token;

  final bool isQc;

  final PublicationRepository repository;

  const PublicationScreen({
    super.key,

    required this.batchId,

    required this.batchVersion,

    required this.batchStatus,

    required this.token,

    required this.isQc,

    required this.repository,
  });

  @override
  State<PublicationScreen> createState() => _PublicationScreenState();
}

class _PublicationScreenState extends State<PublicationScreen> {
  PublicationModel? _publication;
  bool _revokedHere = false;

  bool get _canPublish =>
      widget.isQc &&
      !_revokedHere &&
      widget.batchStatus == 'APPROVED' &&
      _publication?.isPublished != true;

  bool _loading = true;

  bool _busy = false;

  String? _error;

  @override
  void initState() {
    super.initState();

    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      final result = await widget.repository.getPublication(
        token: widget.token,

        batchId: widget.batchId,

        isQc: widget.isQc,
      );

      if (!mounted) return;

      setState(() {
        _publication = result;
      });
    } on PublicationNotFound {
      if (mounted) setState(() => _publication = null);
    } catch (error) {
      if (!mounted) return;

      setState(() {
        _error = networkMessage(error);
      });
    } finally {
      if (mounted) {
        setState(() {
          _loading = false;
        });
      }
    }
  }

  Future<void> _publish() async {
    if (_busy || !_canPublish) return;

    bool includeApprovedPhotos = false;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, updateDialog) => AlertDialog(
          title: const Text('Công bố hồ sơ?'),

          content: CheckboxListTile(
            value: includeApprovedPhotos,
            onChanged: (value) =>
                updateDialog(() => includeApprovedPhotos = value == true),
            title: const Text('Công khai tất cả ảnh minh chứng đã duyệt'),
            subtitle: const Text(
              'Người có mã QR sẽ xem được ảnh trong hồ sơ kiểm định này.',
            ),
          ),

          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),

              child: const Text('Hủy'),
            ),

            FilledButton(
              onPressed: () => Navigator.pop(context, true),

              child: const Text('Công bố'),
            ),
          ],
        ),
      ),
    );

    if (!mounted || confirmed != true || _busy) return;

    setState(() {
      _busy = true;
      _error = null;
    });

    try {
      final result = await widget.repository.publish(
        token: widget.token,

        batchId: widget.batchId,

        version: widget.batchVersion,
        includeApprovedPhotos: includeApprovedPhotos,
      );

      if (!mounted) return;

      setState(() {
        _publication = result;
      });
    } catch (error) {
      if (!mounted) return;

      setState(() {
        _error = networkMessage(error);
      });
    } finally {
      if (mounted) {
        setState(() {
          _busy = false;
        });
      }
    }
  }

  Future<void> _revoke() async {
    final publication = _publication;

    if (publication == null || _busy || !widget.isQc) return;

    String reason = '';

    final confirmed = await showDialog<bool>(
      context: context,

      builder: (context) => AlertDialog(
        title: const Text('Thu hồi hồ sơ?'),

        content: TextField(
          maxLines: 3,

          maxLength: 2000,

          onChanged: (value) {
            reason = value;
          },

          decoration: const InputDecoration(labelText: 'Lý do thu hồi'),
        ),

        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),

            child: const Text('Hủy'),
          ),

          FilledButton(
            onPressed: () {
              if (reason.trim().isEmpty) return;

              Navigator.pop(context, true);
            },

            child: const Text('Thu hồi'),
          ),
        ],
      ),
    );

    if (!mounted || confirmed != true || _busy) return;

    setState(() {
      _busy = true;
      _error = null;
    });

    try {
      final result = await widget.repository.revoke(
        token: widget.token,

        batchId: publication.batchId,

        version: publication.batchVersion,

        reason: reason.trim(),
      );

      if (!mounted) return;

      setState(() {
        _publication = result;
        _revokedHere = true;
      });
    } catch (error) {
      if (!mounted) return;

      setState(() {
        _error = networkMessage(error);
      });
    } finally {
      if (mounted) {
        setState(() {
          _busy = false;
        });
      }
    }
  }

  Future<void> _copyUrl(String url) async {
    await Clipboard.setData(ClipboardData(text: url));

    if (!mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Đã sao chép đường dẫn truy xuất')),
    );
  }

  @override
  Widget build(BuildContext context) {
    final publication = _publication;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Hồ sơ truy xuất'),

        actions: [
          IconButton(
            onPressed: _busy || _loading ? null : _load,

            icon: const Icon(Icons.refresh),
          ),
        ],
      ),

      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.all(20),

              children: [
                if (_error != null)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 16),

                    child: Text(
                      _error!,

                      style: const TextStyle(color: Colors.red),
                    ),
                  ),

                if (_canPublish)
                  FilledButton.icon(
                    onPressed: _busy ? null : _publish,

                    icon: const Icon(Icons.qr_code),

                    label: Text(
                      _busy
                          ? 'Đang công bố...'
                          : publication == null
                          ? 'Công bố và phát hành QR'
                          : 'Công bố lại hồ sơ',
                    ),
                  ),

                if (publication == null && !widget.isQc)
                  const Text(
                    'Chưa có hồ sơ công bố '
                    'để hiển thị QR.',
                  ),

                if (publication != null && publication.isPublished) ...[
                  const Center(
                    child: Text(
                      'Hồ sơ đã công bố',

                      style: TextStyle(
                        fontSize: 24,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ),

                  const SizedBox(height: 20),

                  Center(
                    child: Container(
                      color: Colors.white,

                      padding: const EdgeInsets.all(12),

                      child: QrImageView(
                        data: publication.traceUrl,

                        version: QrVersions.auto,

                        size: 250,
                      ),
                    ),
                  ),

                  const SizedBox(height: 20),

                  Text(
                    'Phiên bản hồ sơ: '
                    '${publication.publicationVersion}',

                    textAlign: TextAlign.center,
                  ),

                  const SizedBox(height: 12),

                  SelectableText(
                    publication.traceUrl,

                    textAlign: TextAlign.center,
                  ),

                  const SizedBox(height: 16),

                  OutlinedButton.icon(
                    onPressed: () => _copyUrl(publication.traceUrl),

                    icon: const Icon(Icons.copy),

                    label: const Text('Sao chép đường dẫn'),
                  ),

                  if (widget.isQc)
                    OutlinedButton(
                      onPressed: _busy ? null : _revoke,

                      child: const Text(
                        'Thu hồi hồ sơ',
                        style: TextStyle(color: Colors.red),
                      ),
                    ),
                ],

                if (publication != null && !publication.isPublished)
                  Text(
                    _canPublish
                        ? 'Lô đã được duyệt lại. Có thể công bố phiên bản mới trên cùng mã QR.'
                        : 'Hồ sơ đã thu hồi. Nhà vườn gửi lại lô để QC kiểm định và duyệt trước khi công bố lại.',
                  ),
              ],
            ),
    );
  }
}
