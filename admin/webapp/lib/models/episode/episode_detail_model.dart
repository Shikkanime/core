import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/core/network/proto/annotations.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';
import 'package:shikkanime_admin/models/episode/episode_localization_model.dart';
import 'package:shikkanime_admin/models/episode/episode_release_model.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/models/metadata/metadata_link_model.dart';
import 'package:shikkanime_admin/models/shikk_model.dart';

part 'episode_detail_model.g.dart';

/// Full administration view of one episode.
@ProtoMessage()
@JsonSerializable(createToJson: false)
class EpisodeDetailModel implements ShikkModel {
  @override
  final String id;
  final String? animeId;
  final int season;

  @JsonKey(unknownEnumValue: EpisodeType.unknown)
  final EpisodeType episodeType;
  final int number;
  final DateTime releaseDateTime;
  final int duration;
  @override
  final DateTime? createdAt;
  @override
  final DateTime? updatedAt;
  final List<EpisodeLocalizationModel> localizations;
  final List<EpisodeReleaseModel> releases;
  final List<ImageModel> images;

  /// Links to the external metadata platforms, empty when none was resolved.
  @JsonKey(defaultValue: <MetadataLinkModel>[])
  final List<MetadataLinkModel> metadataLinks;

  /// `true` when an administrator pinned [releaseDateTime]: platform harvests keep
  /// updating the other episode fields but never overwrite it again.
  @JsonKey(defaultValue: false)
  final bool manualReleaseDate;

  /// `true` when the broadcast date is not manually managed and no platform release
  /// reports it: the stored date drifted from its sources.
  @JsonKey(defaultValue: false)
  final bool releaseDateOutOfSync;

  const EpisodeDetailModel(
    this.id,
    this.animeId,
    this.season,
    this.episodeType,
    this.number,
    this.releaseDateTime,
    this.duration,
    this.createdAt,
    this.updatedAt,
    this.localizations,
    this.releases,
    this.images,
    this.metadataLinks, {
    this.manualReleaseDate = false,
    this.releaseDateOutOfSync = false,
  });

  factory EpisodeDetailModel.fromJson(Map<String, dynamic> json) =>
      _$EpisodeDetailModelFromJson(json);

  /// Title displayed for the episode: the French one when it exists, the first one otherwise.
  String? get displayTitle {
    for (final localization in localizations) {
      if (localization.locale.name.startsWith('FR') &&
          localization.title != null) {
        return localization.title;
      }
    }

    for (final localization in localizations) {
      if (localization.title != null) {
        return localization.title;
      }
    }

    return null;
  }
}
