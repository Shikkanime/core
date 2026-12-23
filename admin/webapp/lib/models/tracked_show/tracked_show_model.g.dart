// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'tracked_show_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

TrackedShowModel _$TrackedShowModelFromProtobuf(Uint8List bytes) =>
    _$TrackedShowModelReadProtobuf(ProtobufReader(bytes), bytes.length);

TrackedShowModel _$TrackedShowModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  String f0 = '';
  Platform f1 = Platform.unknown;
  String f2 = '';
  String? f3;
  bool f4 = false;
  String? f5;
  String? f6;
  DateTime? f7;
  DateTime? f8;
  DateTime? f9;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = switch (reader.readVarint()) {
          0 => Platform.ANIMATION_DIGITAL_NETWORK,
          1 => Platform.CRUNCHYROLL,
          2 => Platform.DISNEY_PLUS,
          3 => Platform.NETFLIX,
          4 => Platform.PRIME_VIDEO,
          _ => Platform.unknown,
        };
      case 3:
        f2 = reader.readString();
      case 4:
        f3 = reader.readString();
      case 5:
        f4 = reader.readBool();
      case 6:
        f5 = reader.readString();
      case 7:
        f6 = reader.readString();
      case 8:
        f7 = reader.readDateTime();
      case 9:
        f8 = reader.readDateTime();
      case 10:
        f9 = reader.readDateTime();
      default:
        reader.skip(wire);
    }
  }
  return TrackedShowModel(f0, f1, f2, f3, f4, f5, f6, f7, f8, f9);
}

TrackedShowModel _$TrackedShowModelFromCbor(Uint8List bytes) =>
    _$TrackedShowModelReadCbor(CborReader(bytes));

TrackedShowModel _$TrackedShowModelReadCbor(CborReader reader) {
  String f0 = '';
  Platform f1 = Platform.unknown;
  String f2 = '';
  String? f3;
  bool f4 = false;
  String? f5;
  String? f6;
  DateTime? f7;
  DateTime? f8;
  DateTime? f9;
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'platform':
        f1 = switch (reader.readString()) {
          'ANIMATION_DIGITAL_NETWORK' => Platform.ANIMATION_DIGITAL_NETWORK,
          'CRUNCHYROLL' => Platform.CRUNCHYROLL,
          'DISNEY_PLUS' => Platform.DISNEY_PLUS,
          'NETFLIX' => Platform.NETFLIX,
          'PRIME_VIDEO' => Platform.PRIME_VIDEO,
          _ => Platform.unknown,
        };
      case 'platformId':
        f2 = reader.readString();
      case 'label':
        if (reader.peekIsNull()) {
          reader.readNull();
          f3 = null;
        } else {
          f3 = reader.readString();
        }
      case 'enabled':
        f4 = reader.readBool();
      case 'animeId':
        if (reader.peekIsNull()) {
          reader.readNull();
          f5 = null;
        } else {
          f5 = reader.readString();
        }
      case 'animeTitle':
        if (reader.peekIsNull()) {
          reader.readNull();
          f6 = null;
        } else {
          f6 = reader.readString();
        }
      case 'lastDetectedAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f7 = null;
        } else {
          f7 = reader.readDateTime();
        }
      case 'createdAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f8 = null;
        } else {
          f8 = reader.readDateTime();
        }
      case 'updatedAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f9 = null;
        } else {
          f9 = reader.readDateTime();
        }
      default:
        reader.skip();
    }
  });
  return TrackedShowModel(f0, f1, f2, f3, f4, f5, f6, f7, f8, f9);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

TrackedShowModel _$TrackedShowModelFromJson(Map<String, dynamic> json) =>
    TrackedShowModel(
      json['id'] as String,
      $enumDecode(
        _$PlatformEnumMap,
        json['platform'],
        unknownValue: Platform.unknown,
      ),
      json['platformId'] as String,
      json['label'] as String?,
      json['enabled'] as bool,
      json['animeId'] as String?,
      json['animeTitle'] as String?,
      json['lastDetectedAt'] == null
          ? null
          : DateTime.parse(json['lastDetectedAt'] as String),
      json['createdAt'] == null
          ? null
          : DateTime.parse(json['createdAt'] as String),
      json['updatedAt'] == null
          ? null
          : DateTime.parse(json['updatedAt'] as String),
    );

const _$PlatformEnumMap = {
  Platform.ANIMATION_DIGITAL_NETWORK: 'ANIMATION_DIGITAL_NETWORK',
  Platform.CRUNCHYROLL: 'CRUNCHYROLL',
  Platform.DISNEY_PLUS: 'DISNEY_PLUS',
  Platform.NETFLIX: 'NETFLIX',
  Platform.PRIME_VIDEO: 'PRIME_VIDEO',
  Platform.unknown: 'unknown',
};
