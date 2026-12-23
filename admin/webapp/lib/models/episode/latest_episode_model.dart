import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';

part 'latest_episode_model.g.dart';

/// One recently released episode, with the anime it belongs to.
///
/// The row is the release list view of the API: [animeTitle] is the normalized title of the anime,
/// [title] the main title of the episode. The episode identity - season, type and number - is what
/// identifies it when it has no localized text yet.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class LatestEpisodeModel {
  /// Unique identifier of the episode.
  final String id;

  /// Identifier of the parent anime.
  final String animeId;

  /// Normalized title of the parent anime.
  final String animeTitle;

  /// Season number containing this episode.
  final int season;

  /// Classification of the episode.
  @JsonKey(unknownEnumValue: EpisodeType.unknown)
  final EpisodeType episodeType;

  /// Episode number within [season].
  final int number;

  /// Scheduled or actual broadcast timestamp.
  final DateTime releaseDateTime;

  /// Main episode title, or `null` when absent.
  final String? title;

  /// Number of platform releases linked to this episode.
  final int releaseCount;

  /// Number of localized entries attached to this episode.
  final int localizationCount;

  /// Creates a [LatestEpisodeModel] with [id], [animeId], [animeTitle],
  /// [season], [episodeType], [number], [releaseDateTime], [title],
  /// [releaseCount], and [localizationCount].
  const LatestEpisodeModel(
    this.id,
    this.animeId,
    this.animeTitle,
    this.season,
    this.episodeType,
    this.number,
    this.releaseDateTime,
    this.title,
    this.releaseCount,
    this.localizationCount,
  );

  /// Decodes a [LatestEpisodeModel] from a decoded [json] map.
  factory LatestEpisodeModel.fromJson(Map<String, dynamic> json) =>
      _$LatestEpisodeModelFromJson(json);

  /// Decodes a [LatestEpisodeModel] directly from Protobuf [bytes].
  factory LatestEpisodeModel.fromProtobuf(Uint8List bytes) =>
      _$LatestEpisodeModelFromProtobuf(bytes);

  /// Decodes a [LatestEpisodeModel] directly from CBOR [bytes].
  factory LatestEpisodeModel.fromCbor(Uint8List bytes) =>
      _$LatestEpisodeModelFromCbor(bytes);
}
