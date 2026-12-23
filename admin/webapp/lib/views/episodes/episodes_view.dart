import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/core/widgets/pagination_bar.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/viewmodels/latest_episodes_view_model.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_dialog.dart';
import 'package:shikkanime_admin/views/episodes/widgets/episodes_body.dart';

/// Screen of every stored episode, newest release first.
///
/// The sort is a server concern: the list asks for one page ordered by the broadcast date of the
/// episode, newest first, instead of loading the table to sort it. Each row pushes the episode
/// detail on top of this list, so the back button returns here with the page preserved.
class LatestEpisodesView extends StatefulWidget {
  /// Creates the latest episodes screen with an optional widget [key].
  const LatestEpisodesView({super.key});

  @override
  State<LatestEpisodesView> createState() => _LatestEpisodesViewState();
}

class _LatestEpisodesViewState extends State<LatestEpisodesView> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback(
      (_) => context.read<LatestEpisodesViewModel>().load(),
    );
  }

  /// Opens the bulk release date dialog for the episodes selected in [viewModel] using [context].
  Future<void> _openBulkDialog(
    BuildContext context,
    LatestEpisodesViewModel viewModel,
  ) async {
    final localizations = AppLocalizations.of(context)!;
    final count = viewModel.selectedCount;
    final updated = await showDialog<bool>(
      context: context,
      builder: (_) => BulkReleaseDateDialog(
        episodes: viewModel.selectedEpisodes,
        onSubmit: viewModel.updateSelectedReleaseDates,
      ),
    );

    if (updated == true && context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(localizations.releaseDatesUpdated(count))),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final viewModel = context.watch<LatestEpisodesViewModel>();

    return Scaffold(
      appBar: AppBar(
        title: Text(localizations.episodes),
        actions: [
          if (viewModel.hasSelection) ...[
            FilledButton.tonalIcon(
              onPressed: viewModel.isUpdatingReleaseDates
                  ? null
                  : () => _openBulkDialog(context, viewModel),
              icon: const Icon(Icons.edit_calendar, size: 18),
              label: Text(localizations.editReleaseDates),
            ),
            IconButton(
              onPressed: viewModel.isUpdatingReleaseDates
                  ? null
                  : viewModel.clearSelection,
              tooltip: localizations.clearSelection,
              icon: const Icon(Icons.close),
            ),
            const SizedBox(width: 8),
          ],
        ],
      ),
      body: Column(
        children: [
          Expanded(child: EpisodesBody(viewModel: viewModel)),
          PaginationBar(
            page: viewModel.page,
            totalPages: viewModel.totalPages,
            itemLabel: localizations.episodeCount(viewModel.total),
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
