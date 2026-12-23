import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';
import 'package:shikkanime_admin/models/shikk_model.dart';

part 'tracked_show_model.g.dart';

/// Administration view of a streaming platform show tracked for periodic harvesting.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class TrackedShowModel implements ShikkModel {
  @override
  final String id;

  /// Streaming platform where the show is tracked.
  @JsonKey(unknownEnumValue: Platform.unknown)
  final Platform platform;

  /// Identifier of the show on [platform].
  final String platformId;

  /// Optional administrator label for this show.
  final String? label;

  /// Whether periodic harvesting is active for this show.
  final bool enabled;

  /// Identifier of the matched anime, or `null` if unlinked.
  final String? animeId;

  /// Title of the matched anime, or `null` if unlinked.
  final String? animeTitle;

  /// Timestamp when a new episode was last detected, or `null` if never.
  final DateTime? lastDetectedAt;

  @override
  final DateTime? createdAt;

  @override
  final DateTime? updatedAt;

  /// Creates a [TrackedShowModel] with [id], [platform], [platformId],
  /// [label], [enabled], [animeId], [animeTitle], [lastDetectedAt],
  /// [createdAt], and [updatedAt].
  const TrackedShowModel(
    this.id,
    this.platform,
    this.platformId,
    this.label,
    this.enabled,
    this.animeId,
    this.animeTitle,
    this.lastDetectedAt,
    this.createdAt,
    this.updatedAt,
  );

  /// Decodes a [TrackedShowModel] from a decoded [json] map.
  factory TrackedShowModel.fromJson(Map<String, dynamic> json) =>
      _$TrackedShowModelFromJson(json);

  /// Decodes a [TrackedShowModel] directly from Protobuf [bytes].
  factory TrackedShowModel.fromProtobuf(Uint8List bytes) =>
      _$TrackedShowModelFromProtobuf(bytes);

  /// Decodes a [TrackedShowModel] directly from CBOR [bytes].
  factory TrackedShowModel.fromCbor(Uint8List bytes) =>
      _$TrackedShowModelFromCbor(bytes);
}
