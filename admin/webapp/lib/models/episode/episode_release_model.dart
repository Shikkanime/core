import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/content_locale.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';

part 'episode_release_model.g.dart';

/// One platform release of an episode.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class EpisodeReleaseModel {
  /// Streaming platform publishing this release.
  @JsonKey(unknownEnumValue: Platform.unknown)
  final Platform platform;

  /// Identifier of the episode on [platform].
  final String platformId;

  /// Watch URL for this release on [platform].
  final String url;

  /// Audio language locale of this release.
  @JsonKey(unknownEnumValue: ContentLocale.unknown)
  final ContentLocale audioLocale;

  /// Whether this release is uncensored.
  final bool uncensored;

  /// Release timestamp reported by [platform].
  final DateTime releaseDateTime;

  /// Creates an [EpisodeReleaseModel] with [platform], [platformId], [url],
  /// [audioLocale], [uncensored], and [releaseDateTime].
  const EpisodeReleaseModel(
    this.platform,
    this.platformId,
    this.url,
    this.audioLocale,
    this.uncensored,
    this.releaseDateTime,
  );

  /// Decodes an [EpisodeReleaseModel] from a decoded [json] map.
  factory EpisodeReleaseModel.fromJson(Map<String, dynamic> json) =>
      _$EpisodeReleaseModelFromJson(json);

  /// Decodes an [EpisodeReleaseModel] directly from Protobuf [bytes].
  factory EpisodeReleaseModel.fromProtobuf(Uint8List bytes) =>
      _$EpisodeReleaseModelFromProtobuf(bytes);

  /// Decodes an [EpisodeReleaseModel] directly from CBOR [bytes].
  factory EpisodeReleaseModel.fromCbor(Uint8List bytes) =>
      _$EpisodeReleaseModelFromCbor(bytes);
}
