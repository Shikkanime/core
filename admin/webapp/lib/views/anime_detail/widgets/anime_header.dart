import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/core/widgets/detail_widgets.dart';
import 'package:shikkanime_admin/core/widgets/metadata_link_chips.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/anime/anime_detail_model.dart';
import 'package:shikkanime_admin/models/enums/image_type.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/views/anime_detail/widgets/image_artwork_row.dart';
import 'package:shikkanime_admin/views/anime_detail/widgets/localization_block.dart';
import 'package:url_launcher/url_launcher.dart';

/// Cards of one anime: its identity, audit columns, platforms, translations and artwork.
///
/// One card per section, like the episode detail: the identity card carries no title, every
/// other card opens with a [DetailSectionTitle].
class AnimeHeader extends StatelessWidget {
  const AnimeHeader({
    super.key,
    required this.anime,
    required this.isSavingImage,
    required this.onUpdateImage,
    required this.onResetImage,
  });

  final AnimeDetailModel anime;

  /// Whether an artwork mutation is in flight; the edit actions stay disabled meanwhile.
  final bool isSavingImage;

  /// Overrides the artwork of one type; returns `null` on success or the error to display.
  final Future<String?> Function(ImageModel image, String url) onUpdateImage;

  /// Releases the manual management of one artwork; same result contract as [onUpdateImage].
  final Future<String?> Function(ImageModel image) onResetImage;

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;

    return Column(
      // stretch: the cards must take the whole width like the episode detail ones
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailInfoRow(label: localizations.identifier, value: anime.id),
                DetailInfoRow(
                  label: localizations.ageRating,
                  value: anime.ageRating == null
                      ? '—'
                      : localizations.ageRatingName(anime.ageRating!.name),
                ),
                DetailInfoRow(
                  label: localizations.studio,
                  value: anime.studio ?? '—',
                ),
                DetailInfoRow(
                  label: localizations.createdAt,
                  value: formatOptionalDateTime(anime.createdAt),
                ),
                DetailInfoRow(
                  label: localizations.updatedAt,
                  value: formatOptionalDateTime(anime.updatedAt),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailSectionTitle(title: localizations.genres),
                const SizedBox(height: 8),
                if (anime.genres.isEmpty)
                  const EmptyDetailValue()
                else
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final genre in anime.genres)
                        Chip(
                          visualDensity: VisualDensity.compact,
                          label: Text(localizations.genreName(genre.name)),
                        ),
                    ],
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailSectionTitle(title: localizations.platforms),
                const SizedBox(height: 8),
                if (anime.platforms.isEmpty)
                  const EmptyDetailValue()
                else
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final platform in anime.platforms)
                        if (platform.url == null)
                          Chip(
                            visualDensity: VisualDensity.compact,
                            label: Text(
                              '${localizations.platformName(platform.platform.name)} '
                              '#${platform.platformId}',
                            ),
                          )
                        else
                          ActionChip(
                            visualDensity: VisualDensity.compact,
                            avatar: const Icon(Icons.open_in_new, size: 16),
                            label: Text(
                              '${localizations.platformName(platform.platform.name)} '
                              '#${platform.platformId}',
                            ),
                            onPressed: () => launchUrl(
                              Uri.parse(platform.url!),
                              webOnlyWindowName: '_blank',
                            ),
                          ),
                    ],
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailSectionTitle(title: localizations.metadataLinks),
                const SizedBox(height: 8),
                MetadataLinkChips(links: anime.metadataLinks),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailSectionTitle(title: localizations.localizations),
                const SizedBox(height: 8),
                if (anime.localizations.isEmpty)
                  const EmptyDetailValue()
                else
                  for (final localization in anime.localizations)
                    AnimeLocalizationBlock(localization: localization),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                DetailSectionTitle(title: localizations.artwork),
                const SizedBox(height: 8),
                for (final image in anime.images.editableSlots)
                  ImageArtworkRow(
                    key: image.type == ImageType.unknown
                        ? null
                        : ValueKey(image.type),
                    image: image,
                    enabled: !isSavingImage,
                    onSubmit: (url) => onUpdateImage(image, url),
                    onReset: () => onResetImage(image),
                  ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}
