import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';

part 'episode_summary_model.g.dart';

/// Compact view of one episode in the episode list of an anime.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class EpisodeSummaryModel {
  /// Unique identifier of the episode.
  final String id;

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

  /// Display title of the episode, or `null` when absent.
  final String? title;

  /// Number of platform releases linked to this episode.
  final int releaseCount;

  /// Number of localized entries attached to this episode.
  final int localizationCount;

  /// Creates an [EpisodeSummaryModel] with [id], [season], [episodeType],
  /// [number], [releaseDateTime], [duration], [title], [releaseCount], and
  /// [localizationCount].
  const EpisodeSummaryModel(
    this.id,
    this.season,
    this.episodeType,
    this.number,
    this.releaseDateTime,
    this.duration,
    this.title,
    this.releaseCount,
    this.localizationCount,
  );

  /// Decodes an [EpisodeSummaryModel] from a decoded [json] map.
  factory EpisodeSummaryModel.fromJson(Map<String, dynamic> json) =>
      _$EpisodeSummaryModelFromJson(json);

  /// Decodes an [EpisodeSummaryModel] directly from Protobuf [bytes].
  factory EpisodeSummaryModel.fromProtobuf(Uint8List bytes) =>
      _$EpisodeSummaryModelFromProtobuf(bytes);

  /// Decodes an [EpisodeSummaryModel] directly from CBOR [bytes].
  factory EpisodeSummaryModel.fromCbor(Uint8List bytes) =>
      _$EpisodeSummaryModelFromCbor(bytes);
}
