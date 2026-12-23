import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';

part 'anime_platform_model.g.dart';

/// Source link of an anime on a streaming platform.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class AnimePlatformModel {
  /// Streaming platform hosting this anime.
  @JsonKey(unknownEnumValue: Platform.unknown)
  final Platform platform;

  /// Identifier of the anime on [platform].
  final String platformId;

  /// Public page URL on [platform], or `null` when unavailable.
  final String? url;

  /// Creates an [AnimePlatformModel] for [platform] with [platformId] and optional [url].
  const AnimePlatformModel(this.platform, this.platformId, [this.url]);

  /// Decodes an [AnimePlatformModel] from a decoded [json] map.
  factory AnimePlatformModel.fromJson(Map<String, dynamic> json) =>
      _$AnimePlatformModelFromJson(json);

  /// Decodes an [AnimePlatformModel] directly from Protobuf [bytes].
  factory AnimePlatformModel.fromProtobuf(Uint8List bytes) =>
      _$AnimePlatformModelFromProtobuf(bytes);

  /// Decodes an [AnimePlatformModel] directly from CBOR [bytes].
  factory AnimePlatformModel.fromCbor(Uint8List bytes) =>
      _$AnimePlatformModelFromCbor(bytes);
}
