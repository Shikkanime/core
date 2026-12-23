import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';
import 'package:shikkanime_admin/models/episode/episode_localization_model.dart';
import 'package:shikkanime_admin/models/episode/episode_release_model.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/models/metadata/metadata_link_model.dart';
import 'package:shikkanime_admin/models/shikk_model.dart';

part 'episode_detail_model.g.dart';

/// Full administration view of one episode.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class EpisodeDetailModel implements ShikkModel {
  @override
  final String id;

  /// Identifier of the parent anime, or `null` when absent.
  final String? animeId;

  /// Season number containing this episode.
  final int season;

  /// Classification of the episode.
  @JsonKey(unknownEnumValue: EpisodeType.unknown)
  final EpisodeType episodeType;

  /// Episode number within [season].
  final int number;

  /// Scheduled or actual broadcast timestamp.
  final DateTime releaseDateTime;

  /// Episode runtime in seconds.
  final int duration;
  @override
  final DateTime? createdAt;
  @override
  final DateTime? updatedAt;

  /// Localized titles and descriptions available for this episode.
  final List<EpisodeLocalizationModel> localizations;

  /// Platform release entries associated with this episode.
  final List<EpisodeReleaseModel> releases;

  /// Artwork rows associated with this episode.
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

  /// Creates an [EpisodeDetailModel] with [id], [animeId], [season],
  /// [episodeType], [number], [releaseDateTime], [duration], [createdAt],
  /// [updatedAt], [localizations], [releases], [images], [metadataLinks],
  /// [manualReleaseDate], and [releaseDateOutOfSync].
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

  /// Decodes an [EpisodeDetailModel] from a decoded [json] map.
  factory EpisodeDetailModel.fromJson(Map<String, dynamic> json) =>
      _$EpisodeDetailModelFromJson(json);

  /// Decodes an [EpisodeDetailModel] directly from Protobuf [bytes].
  factory EpisodeDetailModel.fromProtobuf(Uint8List bytes) =>
      _$EpisodeDetailModelFromProtobuf(bytes);

  /// Decodes an [EpisodeDetailModel] directly from CBOR [bytes].
  factory EpisodeDetailModel.fromCbor(Uint8List bytes) =>
      _$EpisodeDetailModelFromCbor(bytes);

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
