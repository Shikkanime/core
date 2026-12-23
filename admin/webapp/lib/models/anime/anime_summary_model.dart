import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';

part 'anime_summary_model.g.dart';

/// Compact view of one anime in the catalog list.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class AnimeSummaryModel {
  /// Unique identifier of the anime.
  final String id;

  /// Display title of the anime.
  final String title;

  /// Normalized title used for searching and sorting.
  final String normalizedTitle;

  /// Streaming platforms where this anime is listed.
  @JsonKey(unknownEnumValue: Platform.unknown)
  final List<Platform> platforms;

  /// Number of localized entries attached to this anime.
  final int localizationCount;

  /// Creates an [AnimeSummaryModel] with [id], [title], [normalizedTitle], [platforms], and [localizationCount].
  const AnimeSummaryModel(
    this.id,
    this.title,
    this.normalizedTitle,
    this.platforms,
    this.localizationCount,
  );

  /// Decodes an [AnimeSummaryModel] from a decoded [json] map.
  factory AnimeSummaryModel.fromJson(Map<String, dynamic> json) =>
      _$AnimeSummaryModelFromJson(json);

  /// Decodes an [AnimeSummaryModel] directly from Protobuf [bytes].
  factory AnimeSummaryModel.fromProtobuf(Uint8List bytes) =>
      _$AnimeSummaryModelFromProtobuf(bytes);

  /// Decodes an [AnimeSummaryModel] directly from CBOR [bytes].
  factory AnimeSummaryModel.fromCbor(Uint8List bytes) =>
      _$AnimeSummaryModelFromCbor(bytes);
}
