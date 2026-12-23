import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/widgets/state_views.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';
import 'package:shikkanime_admin/viewmodels/tracked_show_list_view_model.dart';
import 'package:shikkanime_admin/views/tracked_shows/widgets/tracked_show_row.dart';
import 'package:shikkanime_admin/views/tracked_shows/widgets/tracked_shows_skeleton.dart';

/// Body of the tracked shows screen: skeleton, error, empty state or paged list.
class TrackedShowsBody extends StatelessWidget {
  /// Creates a tracked shows body backed by [viewModel], [onToggleEnabled], [onEditLabel], [onDelete], and [onOpenAnime], with an optional widget [key].
  const TrackedShowsBody({
    super.key,
    required this.viewModel,
    required this.onToggleEnabled,
    required this.onEditLabel,
    required this.onDelete,
    required this.onOpenAnime,
  });

  /// State backing the displayed page.
  final TrackedShowListViewModel viewModel;

  /// Invoked when the enabled switch of a row is toggled.
  final ValueChanged<TrackedShowModel> onToggleEnabled;

  /// Invoked when editing the label of a row.
  final ValueChanged<TrackedShowModel> onEditLabel;

  /// Invoked when requesting deletion of a row.
  final ValueChanged<TrackedShowModel> onDelete;

  /// Invoked when opening the linked anime of a row.
  final ValueChanged<String> onOpenAnime;

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;

    if (viewModel.isLoading && viewModel.shows.isEmpty) {
      return const TrackedShowsSkeleton();
    }

    if (viewModel.error != null && viewModel.shows.isEmpty) {
      return ErrorStateView(message: viewModel.error, onRetry: viewModel.load);
    }

    if (viewModel.shows.isEmpty) {
      return EmptyStateView(
        message: viewModel.query.isEmpty
            ? localizations.noTrackedShows
            : localizations.noTrackedShowResult,
      );
    }

    return Column(
      children: [
        if (viewModel.isLoading) const LinearProgressIndicator(minHeight: 2),
        Expanded(
          child: ListView.separated(
            itemCount: viewModel.shows.length,
            separatorBuilder: (context, index) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final show = viewModel.shows[index];
              final animeId = show.animeId;

              return TrackedShowRow(
                show: show,
                busy: viewModel.isBusy(show.id),
                onToggleEnabled: () => onToggleEnabled(show),
                onEditLabel: () => onEditLabel(show),
                onDelete: () => onDelete(show),
                onOpenAnime: animeId == null ? null : () => onOpenAnime(animeId),
              );
            },
          ),
        ),
      ],
    );
  }
}
