// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'anime_platform_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

AnimePlatformModel _$AnimePlatformModelFromProtobuf(Uint8List bytes) =>
    _$AnimePlatformModelReadProtobuf(ProtobufReader(bytes), bytes.length);

AnimePlatformModel _$AnimePlatformModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  Platform f0 = Platform.unknown;
  String f1 = '';
  String? f2;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = switch (reader.readVarint()) {
          0 => Platform.ANIMATION_DIGITAL_NETWORK,
          1 => Platform.CRUNCHYROLL,
          2 => Platform.DISNEY_PLUS,
          3 => Platform.NETFLIX,
          4 => Platform.PRIME_VIDEO,
          _ => Platform.unknown,
        };
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readString();
      default:
        reader.skip(wire);
    }
  }
  return AnimePlatformModel(f0, f1, f2);
}

AnimePlatformModel _$AnimePlatformModelFromCbor(Uint8List bytes) =>
    _$AnimePlatformModelReadCbor(CborReader(bytes));

AnimePlatformModel _$AnimePlatformModelReadCbor(CborReader reader) {
  Platform f0 = Platform.unknown;
  String f1 = '';
  String? f2;
  reader.readMap((key) {
    switch (key) {
      case 'platform':
        f0 = switch (reader.readString()) {
          'ANIMATION_DIGITAL_NETWORK' => Platform.ANIMATION_DIGITAL_NETWORK,
          'CRUNCHYROLL' => Platform.CRUNCHYROLL,
          'DISNEY_PLUS' => Platform.DISNEY_PLUS,
          'NETFLIX' => Platform.NETFLIX,
          'PRIME_VIDEO' => Platform.PRIME_VIDEO,
          _ => Platform.unknown,
        };
      case 'platformId':
        f1 = reader.readString();
      case 'url':
        if (reader.peekIsNull()) {
          reader.readNull();
          f2 = null;
        } else {
          f2 = reader.readString();
        }
      default:
        reader.skip();
    }
  });
  return AnimePlatformModel(f0, f1, f2);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

AnimePlatformModel _$AnimePlatformModelFromJson(Map<String, dynamic> json) =>
    AnimePlatformModel(
      $enumDecode(
        _$PlatformEnumMap,
        json['platform'],
        unknownValue: Platform.unknown,
      ),
      json['platformId'] as String,
      json['url'] as String?,
    );

const _$PlatformEnumMap = {
  Platform.ANIMATION_DIGITAL_NETWORK: 'ANIMATION_DIGITAL_NETWORK',
  Platform.CRUNCHYROLL: 'CRUNCHYROLL',
  Platform.DISNEY_PLUS: 'DISNEY_PLUS',
  Platform.NETFLIX: 'NETFLIX',
  Platform.PRIME_VIDEO: 'PRIME_VIDEO',
  Platform.unknown: 'unknown',
};
