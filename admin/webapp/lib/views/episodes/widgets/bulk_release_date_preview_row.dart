import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/episodes/release_date_scheduler.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';

/// One episode row inside the bulk release date schedule preview.
///
/// Displays the episode's anime, season/type/number identity, any multi-week gap badge inferred
/// from missing episode numbers, and a button showing its scheduled broadcast timestamp so an
/// administrator can override that episode and cascade the change to following entries.
class BulkReleaseDatePreviewRow extends StatelessWidget {
  /// Creates a preview row for [entry] controlled by [enabled] and [onEditDate], with an optional widget [key].
  const BulkReleaseDatePreviewRow({
    super.key,
    required this.entry,
    required this.enabled,
    required this.onEditDate,
  });

  /// Scheduled release entry rendered by this row.
  final ScheduledEpisodeRelease entry;

  /// Whether the scheduled date button can be activated to override this entry.
  final bool enabled;

  /// Invoked when the administrator clicks the date button to pick a manual override.
  final VoidCallback onEditDate;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;
    final episode = entry.episode;
    final identity = localizations.episodeIdentity(
      episode.season,
      localizations.episodeTypeName(episode.episodeType.name),
      episode.number,
    );
    final weeksGap = entry.weeksFromPrevious;
    final showGapBadge = weeksGap != null && weeksGap > 1;

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Row(
                  children: [
                    Flexible(
                      child: Text(
                        episode.animeTitle,
                        style: theme.textTheme.bodyMedium?.copyWith(
                          color: theme.colorScheme.onSurface,
                          fontWeight: FontWeight.w600,
                        ),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                    if (showGapBadge) ...[
                      const SizedBox(width: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 6,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: theme.colorScheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          localizations.weekGapBadge(weeksGap),
                          style: theme.textTheme.labelSmall?.copyWith(
                            color: theme.colorScheme.onSecondaryContainer,
                          ),
                        ),
                      ),
                    ],
                  ],
                ),
                const SizedBox(height: 2),
                Text(
                  identity,
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                if (episode.title != null) ...[
                  const SizedBox(height: 2),
                  Text(
                    episode.title!,
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(width: 12),
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (entry.isOverridden) ...[
                Tooltip(
                  message: localizations.manualAdjustment,
                  child: Icon(
                    Icons.edit,
                    size: 16,
                    color: theme.colorScheme.primary,
                  ),
                ),
                const SizedBox(width: 6),
              ],
              OutlinedButton.icon(
                onPressed: enabled ? onEditDate : null,
                icon: const Icon(Icons.schedule, size: 16),
                label: Text(formatDateTime(entry.scheduledDateTime)),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
