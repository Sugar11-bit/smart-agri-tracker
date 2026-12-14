import '../../../core/network/network_message.dart';
import 'package:flutter/material.dart';

import '../../../core/security/token_storage.dart';
import '../../farmer_catalog/data/farmer_catalog_repository.dart';
import '../data/farming_log_local_repository.dart';
import 'farming_log_form_screen.dart';
import '../../farmer_catalog/service/farmer_catalog_prefetch_service.dart';
import '../../harvest/data/harvest_batch_repository.dart';
import '../../harvest/data/harvest_event_repository.dart';
import '../../harvest/presentation/harvest_batch_list_screen.dart';
import '../../harvest/presentation/harvest_event_list_screen.dart';

class FarmingLogSelectionScreen extends StatefulWidget {
  final Session session;
  final Map<String, dynamic> plot;
  final FarmerCatalogRepository catalogRepository;
  final FarmingLogLocalRepository logRepository;
  final HarvestEventRepository harvestEventRepository;
  final HarvestBatchRepository harvestBatchRepository;

  const FarmingLogSelectionScreen({
    super.key,
    required this.session,
    required this.plot,
    required this.catalogRepository,
    required this.logRepository,
    required this.harvestEventRepository,
    required this.harvestBatchRepository,
  });

  @override
  State<FarmingLogSelectionScreen> createState() =>
      _FarmingLogSelectionScreenState();
}

class _FarmingLogSelectionScreenState extends State<FarmingLogSelectionScreen> {
  List<Map<String, dynamic>> plantings = [];
  List<Map<String, dynamic>> cycles = [];

  int? selectedPlantingId;
  int? selectedCycleId;

  bool loadingPlantings = false;
  bool loadingCycles = false;
  bool preparingOfflineData = false;
  bool _openingLog = false;

  String? errorMessage;

  // Ngăn kết quả của request cũ ghi đè
  // kết quả khi Farmer đã chọn Planting mới.
  int cycleRequestVersion = 0;

  int get organizationId => widget.plot['organizationId'] as int;

  int get plotId => widget.plot['plotId'] as int;

  Future<void> prepareOfflineData() async {
    if (preparingOfflineData) return;

    setState(() {
      preparingOfflineData = true;
      errorMessage = null;
    });

    try {
      final service = FarmerCatalogPrefetchService(widget.catalogRepository);

      final result = await service.prefetch(
        session: widget.session,
        plots: [widget.plot],
      );

      if (!mounted) return;

      if (result.hasErrors) {
        setState(() {
          errorMessage =
              'Tải chưa hoàn tất. '
              '${result.errors.length} yêu cầu thất bại.';
        });
        return;
      }

      await loadPlantings();

      if (!mounted) return;

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            'Đã xử lý ${result.plantingsProcessed} '
            'Planting và ${result.cyclesLoaded} Cycle. '
            'Kiểm tra dữ liệu cache trước khi offline.',
          ),
        ),
      );
    } catch (error) {
      if (!mounted) return;

      setState(() {
        errorMessage = 'Chuẩn bị dữ liệu chưa hoàn tất: ${networkMessage(error)}';
      });
    } finally {
      if (mounted) {
        setState(() => preparingOfflineData = false);
      }
    }
  }

  @override
  void initState() {
    super.initState();
    loadPlantings();
  }

  Future<void> loadPlantings() async {
    setState(() {
      loadingPlantings = true;
      errorMessage = null;

      plantings = [];
      cycles = [];
      selectedPlantingId = null;
      selectedCycleId = null;

      cycleRequestVersion++;
    });

    try {
      final result = await widget.catalogRepository.loadPlantings(
        session: widget.session,
        organizationId: organizationId,
        plotId: plotId,
      );

      if (!mounted) return;

      setState(() {
        plantings = result;
      });
    } catch (error) {
      if (!mounted) return;

      setState(() {
        errorMessage = 'Không tải được cây trồng: ${networkMessage(error)}';
      });
    } finally {
      if (mounted) {
        setState(() => loadingPlantings = false);
      }
    }
  }

  Future<void> selectPlanting(int? plantingId) async {
    final requestVersion = ++cycleRequestVersion;

    setState(() {
      selectedPlantingId = plantingId;
      selectedCycleId = null;
      cycles = [];
      errorMessage = null;
      loadingCycles = plantingId != null;
    });

    if (plantingId == null) return;

    try {
      final result = await widget.catalogRepository.loadCycles(
        session: widget.session,
        organizationId: organizationId,
        plantingId: plantingId,
      );

      if (!mounted || requestVersion != cycleRequestVersion) {
        return;
      }

      setState(() {
        cycles = result;
      });
    } catch (error) {
      if (!mounted || requestVersion != cycleRequestVersion) {
        return;
      }

      setState(() {
        errorMessage = 'Không tải được kỳ sản xuất: ${networkMessage(error)}';
      });
    } finally {
      if (mounted && requestVersion == cycleRequestVersion) {
        setState(() => loadingCycles = false);
      }
    }
  }

  String _cropLabel(Map<String, dynamic> planting) {
    final name = (planting['cropName'] as String?)?.trim();
    return name == null || name.isEmpty ? 'Cây trồng' : name;
  }

  String _cycleLabel(Map<String, dynamic> cycle) {
    final start = DateTime.tryParse(cycle['startDate']?.toString() ?? '');
    final end = DateTime.tryParse(cycle['endDate']?.toString() ?? '');
    final dates = MaterialLocalizations.of(context);
    if (start != null && end != null) {
      return '${dates.formatCompactDate(start)} – ${dates.formatCompactDate(end)}';
    }
    if (start != null) return 'Từ ${dates.formatCompactDate(start)}';
    final year = cycle['cycleYear'];
    return year == null ? 'Kỳ sản xuất' : 'Kỳ sản xuất năm $year';
  }

  Map<String, dynamic>? get _selectedPlanting => plantings
      .where(
        (item) =>
            item['id'] == selectedPlantingId &&
            item['plotId'] == plotId &&
            item['status'] == 'ACTIVE',
      )
      .firstOrNull;
  Map<String, dynamic>? get _selectedCycle => cycles
      .where(
        (item) =>
            item['id'] == selectedCycleId &&
            item['organizationId'] == organizationId &&
            item['plantingId'] == selectedPlantingId,
      )
      .firstOrNull;

  Future<void> openFarmingLogForm() async {
    final planting = _selectedPlanting;
    final cycle = _selectedCycle;
    if (planting == null || cycle == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Cây trồng hoặc kỳ sản xuất không hợp lệ'),
        ),
      );
      return;
    }

    final cropLabel = _cropLabel(planting);
    final cycleLabel = _cycleLabel(cycle);

    if (_openingLog) return;
    setState(() => _openingLog = true);
    try {
      final saved = await Navigator.push<bool>(
        context,
        MaterialPageRoute(
          builder: (_) => FarmingLogFormScreen(
            session: widget.session,
            plot: widget.plot,
            repository: widget.logRepository,
            plantingId: planting['id'] as int,
            productionCycleId: cycle['id'] as int,
            cropLabel: cropLabel,
            cycleLabel: cycleLabel,
          ),
        ),
      );

      if (saved == true && mounted) {
        Navigator.pop(context, true);
      }
    } finally {
      if (mounted) setState(() => _openingLog = false);
    }
  }

  void _openHarvestEvents() {
    final cycleId = _selectedCycle?['id'] as int?;
    if (_selectedPlanting == null || cycleId == null) return;

    Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => HarvestEventListScreen(
          productionCycleId: cycleId,
          token: widget.session.token,
          repository: widget.harvestEventRepository,
        ),
      ),
    );
  }

  void _openHarvestBatches() {
    final cycleId = _selectedCycle?['id'] as int?;
    if (_selectedPlanting == null || cycleId == null) return;

    Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => HarvestBatchListScreen(
          productionCycleId: cycleId,
          token: widget.session.token,
          repository: widget.harvestBatchRepository,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final canOpenCycle =
        !_openingLog &&
        !loadingPlantings &&
        !loadingCycles &&
        !preparingOfflineData &&
        _selectedPlanting != null &&
        _selectedCycle != null;

    return Scaffold(
      appBar: AppBar(title: const Text('Chọn cây trồng và kỳ sản xuất')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            child: ListTile(
              leading: const Icon(Icons.grass),
              title: Text('${widget.plot['plotName']}'),
            ),
          ),
          //
          const SizedBox(height: 12),

          OutlinedButton.icon(
            onPressed: preparingOfflineData || loadingPlantings || loadingCycles
                ? null
                : prepareOfflineData,
            icon: preparingOfflineData
                ? const SizedBox(
                    width: 18,
                    height: 18,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.download_for_offline),
            label: Text(
              preparingOfflineData
                  ? 'Đang chuẩn bị dữ liệu...'
                  : 'Chuẩn bị dữ liệu offline',
            ),
          ),

          const SizedBox(height: 20),

          const Text(
            '1. Chọn cây trồng',
            style: TextStyle(fontWeight: FontWeight.bold, fontSize: 17),
          ),

          const SizedBox(height: 10),

          if (loadingPlantings) const LinearProgressIndicator(),

          DropdownButtonFormField<int>(
            key: ValueKey('planting-${selectedPlantingId ?? "none"}'),
            initialValue: selectedPlantingId,
            isExpanded: true,
            decoration: const InputDecoration(
              labelText: 'Cây trồng',
              border: OutlineInputBorder(),
            ),
            items: plantings.map((planting) {
              return DropdownMenuItem<int>(
                value: planting['id'] as int,
                child: Text(
                  _cropLabel(planting),
                  overflow: TextOverflow.ellipsis,
                ),
              );
            }).toList(),
            onChanged: loadingPlantings || preparingOfflineData
                ? null
                : selectPlanting,
          ),

          if (!loadingPlantings && plantings.isEmpty)
            const Padding(
              padding: EdgeInsets.only(top: 8),
              child: Text(
                'Chưa có dữ liệu cây trồng. '
                'Hãy tải dữ liệu khi có mạng.',
              ),
            ),

          const SizedBox(height: 24),

          const Text(
            '2. Chọn kỳ sản xuất',
            style: TextStyle(fontWeight: FontWeight.bold, fontSize: 17),
          ),

          const SizedBox(height: 10),

          if (loadingCycles) const LinearProgressIndicator(),

          DropdownButtonFormField<int>(
            key: ValueKey(
              'cycle-$selectedPlantingId-'
              '${selectedCycleId ?? "none"}',
            ),
            initialValue: selectedCycleId,
            isExpanded: true,
            decoration: const InputDecoration(
              labelText: 'Kỳ sản xuất',
              border: OutlineInputBorder(),
            ),
            items: cycles.map((cycle) {
              return DropdownMenuItem<int>(
                value: cycle['id'] as int,
                child: Text(
                  _cycleLabel(cycle),
                  overflow: TextOverflow.ellipsis,
                ),
              );
            }).toList(),
            onChanged:
                selectedPlantingId == null ||
                    loadingCycles ||
                    preparingOfflineData
                ? null
                : (value) {
                    setState(() {
                      selectedCycleId = value;
                    });
                  },
          ),

          if (errorMessage != null) ...[
            const SizedBox(height: 16),
            Text(
              errorMessage!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          ],

          const SizedBox(height: 24),

          FilledButton.icon(
            onPressed: canOpenCycle ? openFarmingLogForm : null,
            icon: const Icon(Icons.edit_note),
            label: const Text('Tiếp tục ghi nhật ký'),
          ),

          const SizedBox(height: 12),

          OutlinedButton.icon(
            onPressed: canOpenCycle ? _openHarvestEvents : null,
            icon: const Icon(Icons.agriculture),
            label: const Text('Nhật ký thu hoạch'),
          ),

          const SizedBox(height: 12),

          OutlinedButton.icon(
            onPressed: canOpenCycle ? _openHarvestBatches : null,
            icon: const Icon(Icons.inventory_2_outlined),
            label: const Text('Lô thu hoạch'),
          ),

          const SizedBox(height: 12),

          OutlinedButton.icon(
            onPressed: loadingPlantings || loadingCycles || preparingOfflineData
                ? null
                : loadPlantings,
            icon: const Icon(Icons.refresh),
            label: const Text('Tải lại danh sách'),
          ),
        ],
      ),
    );
  }
}
