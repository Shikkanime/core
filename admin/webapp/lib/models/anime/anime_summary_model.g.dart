// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'anime_summary_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

AnimeSummaryModel _$AnimeSummaryModelFromProtobuf(Uint8List bytes) =>
    _$AnimeSummaryModelReadProtobuf(ProtobufReader(bytes), bytes.length);

AnimeSummaryModel _$AnimeSummaryModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  String f0 = '';
  String f1 = '';
  String f2 = '';
  final f3 = <Platform>[];
  int f4 = 0;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readString();
      case 4:
        if (wire == 2) {
          final packedEnd = reader.pushLimit();
          while (reader.offset < packedEnd) {
            f3.add(switch (reader.readVarint()) {
              0 => Platform.ANIMATION_DIGITAL_NETWORK,
              1 => Platform.CRUNCHYROLL,
              2 => Platform.DISNEY_PLUS,
              3 => Platform.NETFLIX,
              4 => Platform.PRIME_VIDEO,
              _ => Platform.unknown,
            });
          }
        } else {
          f3.add(switch (reader.readVarint()) {
            0 => Platform.ANIMATION_DIGITAL_NETWORK,
            1 => Platform.CRUNCHYROLL,
            2 => Platform.DISNEY_PLUS,
            3 => Platform.NETFLIX,
            4 => Platform.PRIME_VIDEO,
            _ => Platform.unknown,
          });
        }
      case 5:
        f4 = reader.readVarint();
      default:
        reader.skip(wire);
    }
  }
  return AnimeSummaryModel(f0, f1, f2, f3, f4);
}

AnimeSummaryModel _$AnimeSummaryModelFromCbor(Uint8List bytes) =>
    _$AnimeSummaryModelReadCbor(CborReader(bytes));

AnimeSummaryModel _$AnimeSummaryModelReadCbor(CborReader reader) {
  String f0 = '';
  String f1 = '';
  String f2 = '';
  final f3 = <Platform>[];
  int f4 = 0;
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'title':
        f1 = reader.readString();
      case 'normalizedTitle':
        f2 = reader.readString();
      case 'platforms':
        reader.readArray(
          () => f3.add(switch (reader.readString()) {
            'ANIMATION_DIGITAL_NETWORK' => Platform.ANIMATION_DIGITAL_NETWORK,
            'CRUNCHYROLL' => Platform.CRUNCHYROLL,
            'DISNEY_PLUS' => Platform.DISNEY_PLUS,
            'NETFLIX' => Platform.NETFLIX,
            'PRIME_VIDEO' => Platform.PRIME_VIDEO,
            _ => Platform.unknown,
          }),
        );
      case 'localizationCount':
        f4 = reader.readInt();
      default:
        reader.skip();
    }
  });
  return AnimeSummaryModel(f0, f1, f2, f3, f4);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

AnimeSummaryModel _$AnimeSummaryModelFromJson(Map<String, dynamic> json) =>
    AnimeSummaryModel(
      json['id'] as String,
      json['title'] as String,
      json['normalizedTitle'] as String,
      (json['platforms'] as List<dynamic>)
          .map(
            (e) => $enumDecode(
              _$PlatformEnumMap,
              e,
              unknownValue: Platform.unknown,
            ),
          )
          .toList(),
      (json['localizationCount'] as num).toInt(),
    );

const _$PlatformEnumMap = {
  Platform.ANIMATION_DIGITAL_NETWORK: 'ANIMATION_DIGITAL_NETWORK',
  Platform.CRUNCHYROLL: 'CRUNCHYROLL',
  Platform.DISNEY_PLUS: 'DISNEY_PLUS',
  Platform.NETFLIX: 'NETFLIX',
  Platform.PRIME_VIDEO: 'PRIME_VIDEO',
  Platform.unknown: 'unknown',
};
