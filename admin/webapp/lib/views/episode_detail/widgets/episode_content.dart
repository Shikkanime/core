import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/core/format/labels.dart';
import 'package:shikkanime_admin/core/widgets/artwork_preview.dart';
import 'package:shikkanime_admin/core/widgets/detail_widgets.dart';
import 'package:shikkanime_admin/core/widgets/image_type_icon.dart';
import 'package:shikkanime_admin/core/widgets/metadata_link_chips.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/episode/episode_detail_model.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/views/episode_detail/widgets/release_block.dart';
import 'package:shikkanime_admin/views/episode_detail/widgets/release_date_row.dart';

/// Cards of one episode: its identity, its translations, its releases and its artwork.
class EpisodeContent extends StatelessWidget {
  /// Creates detail cards for [episode] using [isSavingReleaseDate], [onUpdateReleaseDate], and [onResetReleaseDate], with an optional widget [key].
  const EpisodeContent({
    super.key,
    required this.episode,
    required this.isSavingReleaseDate,
    required this.onUpdateReleaseDate,
    required this.onResetReleaseDate,
  });

  /// Episode whose identity, translations, releases, and artwork are rendered.
  final EpisodeDetailModel episode;

  /// Whether a broadcast date override or release is in flight.
  final bool isSavingReleaseDate;

  /// Pins a new broadcast date; returns `null` on success or the error to display.
  final Future<String?> Function(DateTime releaseDateTime) onUpdateReleaseDate;

  /// Releases the manual management of the broadcast date; same result contract.
  final Future<String?> Function() onResetReleaseDate;

  /// Builds the episode localizations card using [theme] and [localizations].
  Widget _buildLocalizationsCard(
    ThemeData theme,
    AppLocalizations localizations,
  ) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailSectionTitle(title: localizations.localizations),
          const SizedBox(height: 8),
          if (episode.localizations.isEmpty)
            const EmptyDetailValue()
          else
            for (final localization in episode.localizations)
              Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        LocaleBadge(locale: localeLabel(localization.locale)),
                        const SizedBox(width: 8),
                        Expanded(
                          child: SelectableText(
                            localization.title ?? '—',
                            style: theme.textTheme.bodyMedium?.copyWith(
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 2),
                    SelectableText(
                      localization.description?.isNotEmpty == true
                          ? localization.description!
                          : localizations.noDescription,
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
        ],
      ),
    ),
  );

  /// Builds the episode releases card using [localizations].
  Widget _buildReleasesCard(AppLocalizations localizations) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailSectionTitle(title: localizations.platforms),
          const SizedBox(height: 8),
          if (episode.releases.isEmpty)
            const EmptyDetailValue()
          else
            for (final release in episode.releases)
              ReleaseBlock(release: release),
        ],
      ),
    ),
  );

  /// Builds the episode artwork card using [theme] and [localizations].
  Widget _buildArtworkCard(ThemeData theme, AppLocalizations localizations) =>
      Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              DetailSectionTitle(title: localizations.artwork),
              const SizedBox(height: 8),
              if (episode.images.isEmpty)
                const EmptyDetailValue()
              else
                for (final image in episode.images.displayOrder)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Row(
                      children: [
                        ArtworkPreview(image: image),
                        const SizedBox(width: 10),
                        Tooltip(
                          message: localizations.imageTypeName(image.type.name),
                          child: Icon(
                            imageTypeIcon(image.type),
                            size: 14,
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: SelectableText(
                            '${localizations.imageTypeName(image.type.name)} — '
                            '${image.url}',
                            style: theme.textTheme.bodySmall,
                          ),
                        ),
                      ],
                    ),
                  ),
            ],
          ),
        ),
      );

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailInfoRow(
                  label: localizations.identifier,
                  value: episode.id,
                ),
                DetailInfoRow(
                  label: localizations.animeIdentifier,
                  value: episode.animeId ?? '—',
                  trailing: episode.animeId == null
                      ? null
                      : IconButton(
                          onPressed: () =>
                              context.push(Routes.anime(episode.animeId!)),
                          tooltip: localizations.openAnime,
                          icon: const Icon(Icons.open_in_new, size: 18),
                          visualDensity: VisualDensity.compact,
                        ),
                ),
                DetailInfoRow(
                  label: localizations.season,
                  value: '${episode.season}',
                ),
                DetailInfoRow(
                  label: localizations.episodeType,
                  value: localizations.episodeTypeName(
                    episode.episodeType.name,
                  ),
                ),
                DetailInfoRow(
                  label: localizations.number,
                  value: '${episode.number}',
                ),
                ReleaseDateRow(
                  label: localizations.releaseDate,
                  releaseDateTime: episode.releaseDateTime,
                  manual: episode.manualReleaseDate,
                  outOfSync: episode.releaseDateOutOfSync,
                  enabled: !isSavingReleaseDate,
                  onSubmit: onUpdateReleaseDate,
                  onReset: onResetReleaseDate,
                ),
                DetailInfoRow(
                  label: localizations.duration,
                  value: localizations.durationMinutes(
                    durationInMinutes(episode.duration),
                  ),
                ),
                DetailInfoRow(
                  label: localizations.createdAt,
                  value: formatOptionalDateTime(episode.createdAt),
                ),
                DetailInfoRow(
                  label: localizations.updatedAt,
                  value: formatOptionalDateTime(episode.updatedAt),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        _buildLocalizationsCard(theme, localizations),
        const SizedBox(height: 16),
        _buildReleasesCard(localizations),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailSectionTitle(title: localizations.metadataLinks),
                const SizedBox(height: 8),
                MetadataLinkChips(links: episode.metadataLinks),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        _buildArtworkCard(theme, localizations),
      ],
    );
  }
}
