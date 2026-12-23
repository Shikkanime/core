import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';

/// One episode of the release list: its main title, then the anime, identity and date.
class ReleaseRow extends StatelessWidget {
  /// Creates a release row for [episode] with [selected], [onToggleSelected], [onTap], and an optional widget [key].
  const ReleaseRow({
    super.key,
    required this.episode,
    required this.selected,
    required this.onToggleSelected,
    required this.onTap,
  });

  /// Episode displayed by the row.
  final LatestEpisodeModel episode;

  /// Whether this episode is currently selected for bulk editing.
  final bool selected;

  /// Toggles this episode's inclusion in the bulk edit selection.
  final VoidCallback onToggleSelected;

  /// Opens the episode under its anime.
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;
    final identity = localizations.episodeIdentity(
      episode.season,
      localizations.episodeTypeName(episode.episodeType.name),
      episode.number,
    );
    final metadata = [
      episode.animeTitle,
      identity,
      formatDateTime(episode.releaseDateTime),
      localizations.releaseCount(episode.releaseCount),
    ].join('  ·  ');

    return ListTile(
      dense: true,
      contentPadding: const EdgeInsets.symmetric(horizontal: 16),
      leading: Checkbox(value: selected, onChanged: (_) => onToggleSelected()),
      title: Text(
        episode.title ?? identity,
        style: theme.textTheme.bodyLarge,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      subtitle: Text(
        metadata,
        style: theme.textTheme.bodySmall?.copyWith(
          color: theme.colorScheme.onSurfaceVariant,
        ),
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      trailing: Icon(
        Icons.chevron_right,
        size: 18,
        color: theme.colorScheme.onSurfaceVariant,
      ),
      onTap: onTap,
    );
  }
}
