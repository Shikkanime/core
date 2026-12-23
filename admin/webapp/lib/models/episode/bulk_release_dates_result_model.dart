import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';

part 'bulk_release_dates_result_model.g.dart';

/// Summary of a bulk manual broadcast date update.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class BulkReleaseDatesResultModel {
  /// Creates a summary carrying the [updatedCount] of updated episodes.
  const BulkReleaseDatesResultModel({required this.updatedCount});

  /// Decodes a [BulkReleaseDatesResultModel] from a decoded JSON, CBOR, or Protobuf [json] map.
  factory BulkReleaseDatesResultModel.fromJson(Map<String, dynamic> json) =>
      _$BulkReleaseDatesResultModelFromJson(json);

  /// Decodes a [BulkReleaseDatesResultModel] directly from Protobuf [bytes].
  factory BulkReleaseDatesResultModel.fromProtobuf(Uint8List bytes) =>
      _$BulkReleaseDatesResultModelFromProtobuf(bytes);

  /// Decodes a [BulkReleaseDatesResultModel] directly from CBOR [bytes].
  factory BulkReleaseDatesResultModel.fromCbor(Uint8List bytes) =>
      _$BulkReleaseDatesResultModelFromCbor(bytes);

  /// Number of episodes whose release date was updated.
  final int updatedCount;
}
