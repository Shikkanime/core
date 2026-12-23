import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/widgets/pagination_bar.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/viewmodels/tracked_show_list_view_model.dart';
import 'package:shikkanime_admin/views/tracked_shows/widgets/add_tracked_show_dialog.dart';
import 'package:shikkanime_admin/views/tracked_shows/widgets/delete_tracked_show_dialog.dart';
import 'package:shikkanime_admin/views/tracked_shows/widgets/edit_tracked_show_dialog.dart';
import 'package:shikkanime_admin/views/tracked_shows/widgets/tracked_shows_body.dart';

/// Administration screen managing Prime Video tracked shows stored in the database.
class TrackedShowsView extends StatefulWidget {
  /// Creates the tracked shows screen with an optional widget [key].
  const TrackedShowsView({super.key});

  @override
  State<TrackedShowsView> createState() => _TrackedShowsViewState();
}

class _TrackedShowsViewState extends State<TrackedShowsView> {
  late final _searchController = TextEditingController(
    text: context.read<TrackedShowListViewModel>().query,
  );

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback(
      (_) => context.read<TrackedShowListViewModel>().load(),
    );
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  /// Opens the dialog to add a tracked show using [viewModel] and shows confirmation on success.
  Future<void> _openAddDialog(TrackedShowListViewModel viewModel) async {
    final localizations = AppLocalizations.of(context)!;
    final added = await showDialog<bool>(
      context: context,
      builder: (context) => AddTrackedShowDialog(viewModel: viewModel),
    );
    if (added == true && mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(localizations.trackedShowAdded)),
      );
    }
  }

  /// Opens the dialog to edit the label of [show] via [viewModel] and shows confirmation on success.
  Future<void> _openEditDialog(
    TrackedShowListViewModel viewModel,
    TrackedShowModel show,
  ) async {
    final localizations = AppLocalizations.of(context)!;
    final updated = await showDialog<bool>(
      context: context,
      builder: (context) => EditTrackedShowDialog(
        show: show,
        viewModel: viewModel,
      ),
    );
    if (updated == true && mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(localizations.trackedShowUpdated)),
      );
    }
  }

  /// Toggles whether [show] is enabled via [viewModel] and reports the outcome in a snackbar.
  Future<void> _toggleEnabled(
    TrackedShowListViewModel viewModel,
    TrackedShowModel show,
  ) async {
    final localizations = AppLocalizations.of(context)!;
    final result = await viewModel.toggleEnabled(show);
    if (!mounted) return;

    final message = result is ApiSuccess<TrackedShowModel>
        ? localizations.trackedShowUpdated
        : localizations.trackedShowActionFailed;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(message)),
    );
  }

  /// Prompts for confirmation before deleting [show] via [viewModel] and reports the outcome.
  Future<void> _confirmDelete(
    TrackedShowListViewModel viewModel,
    TrackedShowModel show,
  ) async {
    final localizations = AppLocalizations.of(context)!;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => DeleteTrackedShowDialog(show: show),
    );
    if (confirmed != true || !mounted) return;

    final result = await viewModel.deleteShow(show);
    if (!mounted) return;

    final message = result is ApiSuccess<void>
        ? localizations.trackedShowDeleted
        : localizations.trackedShowActionFailed;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(message)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final viewModel = context.watch<TrackedShowListViewModel>();

    return Scaffold(
      appBar: AppBar(
        title: Text(localizations.trackedShowsTitle),
        actions: [
          IconButton(
            onPressed: viewModel.isLoading ? null : viewModel.load,
            tooltip: localizations.refresh,
            icon: const Icon(Icons.refresh),
          ),
          Padding(
            padding: const EdgeInsets.only(right: 12),
            child: FilledButton.icon(
              onPressed: () => _openAddDialog(viewModel),
              icon: const Icon(Icons.add, size: 18),
              label: Text(localizations.addTrackedShow),
            ),
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
            child: TextField(
              controller: _searchController,
              onChanged: viewModel.search,
              decoration: InputDecoration(
                prefixIcon: const Icon(Icons.search),
                hintText: localizations.searchTrackedShows,
                border: const OutlineInputBorder(),
                isDense: true,
              ),
            ),
          ),
          Expanded(
            child: TrackedShowsBody(
              viewModel: viewModel,
              onToggleEnabled: (show) => _toggleEnabled(viewModel, show),
              onEditLabel: (show) => _openEditDialog(viewModel, show),
              onDelete: (show) => _confirmDelete(viewModel, show),
              onOpenAnime: (animeId) => context.push(Routes.anime(animeId)),
            ),
          ),
          PaginationBar(
            page: viewModel.page,
            totalPages: viewModel.totalPages,
            itemLabel: localizations.trackedShowCount(viewModel.total),
            onFirst: () => viewModel.goToPage(1),
            onPrevious: () => viewModel.goToPage(viewModel.page - 1),
            onNext: () => viewModel.goToPage(viewModel.page + 1),
            onLast: () => viewModel.goToPage(viewModel.totalPages),
            onGoToPage: viewModel.goToPage,
          ),
        ],
      ),
    );
  }
}
