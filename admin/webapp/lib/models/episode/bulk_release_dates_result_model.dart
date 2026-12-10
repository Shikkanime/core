import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/core/network/proto/annotations.dart';

part 'bulk_release_dates_result_model.g.dart';

/// Summary of a bulk manual broadcast date update.
@ProtoMessage()
@JsonSerializable(createToJson: false)
class BulkReleaseDatesResultModel {
  /// Creates a summary carrying the count of updated episodes.
  const BulkReleaseDatesResultModel({required this.updatedCount});

  /// Decodes a [BulkReleaseDatesResultModel] from a decoded JSON/CBOR/Protobuf map.
  factory BulkReleaseDatesResultModel.fromJson(Map<String, dynamic> json) =>
      _$BulkReleaseDatesResultModelFromJson(json);

  /// Number of episodes whose release date was updated.
  final int updatedCount;
}
