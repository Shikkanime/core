// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'bulk_release_dates_result_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

BulkReleaseDatesResultModel _$BulkReleaseDatesResultModelFromProtobuf(
  Uint8List bytes,
) => _$BulkReleaseDatesResultModelReadProtobuf(
  ProtobufReader(bytes),
  bytes.length,
);

BulkReleaseDatesResultModel _$BulkReleaseDatesResultModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  int f0 = 0;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readVarint();
      default:
        reader.skip(wire);
    }
  }
  return BulkReleaseDatesResultModel(updatedCount: f0);
}

BulkReleaseDatesResultModel _$BulkReleaseDatesResultModelFromCbor(
  Uint8List bytes,
) => _$BulkReleaseDatesResultModelReadCbor(CborReader(bytes));

BulkReleaseDatesResultModel _$BulkReleaseDatesResultModelReadCbor(
  CborReader reader,
) {
  int f0 = 0;
  reader.readMap((key) {
    switch (key) {
      case 'updatedCount':
        f0 = reader.readInt();
      default:
        reader.skip();
    }
  });
  return BulkReleaseDatesResultModel(updatedCount: f0);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

BulkReleaseDatesResultModel _$BulkReleaseDatesResultModelFromJson(
  Map<String, dynamic> json,
) => BulkReleaseDatesResultModel(
  updatedCount: (json['updatedCount'] as num).toInt(),
);
