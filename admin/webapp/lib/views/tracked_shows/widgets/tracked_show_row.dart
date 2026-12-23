import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';

/// Single row displaying a tracked streaming platform show and its quick actions.
class TrackedShowRow extends StatelessWidget {
  /// Creates a row for [show] using [busy], [onToggleEnabled], [onEditLabel], [onDelete], optional [onOpenAnime], and optional widget [key].
  const TrackedShowRow({
    super.key,
    required this.show,
    required this.busy,
    required this.onToggleEnabled,
    required this.onEditLabel,
    required this.onDelete,
    this.onOpenAnime,
  });

  /// Tracked show rendered by this row.
  final TrackedShowModel show;

  /// Whether a mutation request is currently running for [show].
  final bool busy;

  /// Invoked when the administrator toggles the enabled switch.
  final VoidCallback onToggleEnabled;

  /// Invoked when the administrator edits the optional label.
  final VoidCallback onEditLabel;

  /// Invoked when the administrator asks to delete this entry.
  final VoidCallback onDelete;

  /// Opens the linked anime detail screen when the show has already been harvested.
  final VoidCallback? onOpenAnime;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;
    final displayTitle = show.animeTitle ?? show.label ?? show.platformId;
    final detectedText = show.lastDetectedAt == null
        ? localizations.neverDetected
        : formatDateTime(show.lastDetectedAt!);
    final metadataParts = [
      localizations.platformName(show.platform.name),
      show.platformId,
      if (show.animeTitle != null && show.label != null) show.label!,
      '${localizations.lastDetected}: $detectedText',
    ];

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      child: Row(
        children: [
          Icon(
            Icons.live_tv_outlined,
            size: 20,
            color: show.enabled
                ? theme.colorScheme.primary
                : theme.colorScheme.onSurfaceVariant,
          ),
          const SizedBox(width: 12),
          Expanded(
            child: InkWell(
              onTap: onOpenAnime,
              borderRadius: BorderRadius.circular(4),
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 2),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      displayTitle,
                      style: theme.textTheme.bodyLarge?.copyWith(
                        fontWeight: FontWeight.w600,
                      ),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                    const SizedBox(height: 2),
                    Text(
                      metadataParts.join('  ·  '),
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(width: 8),
          if (onOpenAnime != null)
            IconButton(
              onPressed: onOpenAnime,
              tooltip: localizations.openAnime,
              icon: const Icon(Icons.open_in_new, size: 18),
            ),
          IconButton(
            onPressed: busy ? null : onEditLabel,
            tooltip: localizations.editLabel,
            icon: const Icon(Icons.edit_outlined, size: 18),
          ),
          IconButton(
            onPressed: busy ? null : onDelete,
            tooltip: localizations.deleteTrackedShow,
            icon: const Icon(Icons.delete_outline, size: 18),
          ),
          const SizedBox(width: 4),
          Switch(
            value: show.enabled,
            onChanged: busy ? null : (_) => onToggleEnabled(),
          ),
        ],
      ),
    );
  }
}
