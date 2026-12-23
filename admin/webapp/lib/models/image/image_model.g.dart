// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'image_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

ImageModel _$ImageModelFromProtobuf(Uint8List bytes) =>
    _$ImageModelReadProtobuf(ProtobufReader(bytes), bytes.length);

ImageModel _$ImageModelReadProtobuf(ProtobufReader reader, int end) {
  ImageType f0 = ImageType.unknown;
  String f1 = '';
  bool f2 = false;
  String? f3;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = switch (reader.readVarint()) {
          0 => ImageType.THUMBNAIL,
          1 => ImageType.BANNER,
          2 => ImageType.CAROUSEL,
          3 => ImageType.TITLE,
          _ => ImageType.unknown,
        };
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readBool();
      case 4:
        f3 = reader.readString();
      default:
        reader.skip(wire);
    }
  }
  return ImageModel(f0, f1, manual: f2, previewUrl: f3);
}

ImageModel _$ImageModelFromCbor(Uint8List bytes) =>
    _$ImageModelReadCbor(CborReader(bytes));

ImageModel _$ImageModelReadCbor(CborReader reader) {
  ImageType f0 = ImageType.unknown;
  String f1 = '';
  bool f2 = false;
  String? f3;
  reader.readMap((key) {
    switch (key) {
      case 'type':
        f0 = switch (reader.readString()) {
          'THUMBNAIL' => ImageType.THUMBNAIL,
          'BANNER' => ImageType.BANNER,
          'CAROUSEL' => ImageType.CAROUSEL,
          'TITLE' => ImageType.TITLE,
          _ => ImageType.unknown,
        };
      case 'url':
        f1 = reader.readString();
      case 'manual':
        f2 = reader.readBool();
      case 'previewUrl':
        if (reader.peekIsNull()) {
          reader.readNull();
          f3 = null;
        } else {
          f3 = reader.readString();
        }
      default:
        reader.skip();
    }
  });
  return ImageModel(f0, f1, manual: f2, previewUrl: f3);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

ImageModel _$ImageModelFromJson(Map<String, dynamic> json) => ImageModel(
  $enumDecode(
    _$ImageTypeEnumMap,
    json['type'],
    unknownValue: ImageType.unknown,
  ),
  json['url'] as String,
  manual: json['manual'] as bool? ?? false,
  previewUrl: json['previewUrl'] as String?,
);

const _$ImageTypeEnumMap = {
  ImageType.THUMBNAIL: 'THUMBNAIL',
  ImageType.BANNER: 'BANNER',
  ImageType.CAROUSEL: 'CAROUSEL',
  ImageType.TITLE: 'TITLE',
  ImageType.unknown: 'unknown',
};
