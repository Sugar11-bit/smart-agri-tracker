import '../../../core/network/network_message.dart';

import 'package:flutter/material.dart';

import '../data/harvest_event_repository.dart';
import '../models/harvest_event_model.dart';
import 'harvest_event_form_screen.dart';

class HarvestEventListScreen
    extends StatefulWidget {

  final int productionCycleId;
  final String token;
  final HarvestEventRepository repository;

  const HarvestEventListScreen({
    super.key,
    required this.productionCycleId,
    required this.token,
    required this.repository,
  });

  @override
  State<HarvestEventListScreen> createState() =>
      _HarvestEventListScreenState();
}

class _HarvestEventListScreenState
    extends State<HarvestEventListScreen> {

  late Future<List<HarvestEventModel>> _future;

  Future<List<HarvestEventModel>> _load() {

    return widget.repository.getEvents(
      token: widget.token,

      productionCycleId:
          widget.productionCycleId,
    );
  }

  @override
  void initState() {
    super.initState();
    _future = _load();
  }

  void _refresh() {
    setState(() {
      _future = _load();
    });
  }

  Future<void> _openForm() async {

    await Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => HarvestEventFormScreen(

          productionCycleId:
              widget.productionCycleId,

          token: widget.token,

          repository: widget.repository,
        ),
      ),
    );

    if (!mounted) return;

    _refresh();
  }

  @override
  Widget build(BuildContext context) {

    return Scaffold(

      appBar: AppBar(
        title: const Text('Thu hoạch'),

        actions: [
          IconButton(
            onPressed: _refresh,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),

      floatingActionButton:
          FloatingActionButton.extended(

        onPressed: _openForm,

        icon: const Icon(Icons.add),

        label: const Text('Ghi nhận'),
      ),

      body: FutureBuilder<List<HarvestEventModel>>(

        future: _future,

        builder: (context, snapshot) {

          if (snapshot.connectionState ==
              ConnectionState.waiting) {

            return const Center(
              child: CircularProgressIndicator(),
            );
          }

          if (snapshot.hasError) {

            return Center(
              child: Text(
                'Không tải được dữ liệu: '
                '${networkMessage(snapshot.error)}',
              ),
            );
          }

          final events = snapshot.data ?? [];

          if (events.isEmpty) {

            return const Center(
              child: Text(
                'Chưa có lần thu hoạch',
              ),
            );
          }

          return ListView.builder(

            padding: const EdgeInsets.fromLTRB(
              12, 12, 12, 90,
            ),

            itemCount: events.length,

            itemBuilder: (context, index) {

              final event = events[index];

              return Card(
                child: ListTile(

                  leading: const Icon(
                    Icons.agriculture,
                    size: 32,
                  ),

                  title: Text(
                    '${event.quantityKg} kg',

                    style: const TextStyle(
                      fontSize: 22,
                      fontWeight: FontWeight.bold,
                    ),
                  ),

                  subtitle: Text(
                    '${event.harvestDate}\n'
                    '${event.productFormLabel}',
                  ),

                  isThreeLine: true,
                ),
              );
            },
          );
        },
      ),
    );
  }
}
