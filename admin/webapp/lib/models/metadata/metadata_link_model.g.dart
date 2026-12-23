// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'metadata_link_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

MetadataLinkModel _$MetadataLinkModelFromProtobuf(Uint8List bytes) =>
    _$MetadataLinkModelReadProtobuf(ProtobufReader(bytes), bytes.length);

MetadataLinkModel _$MetadataLinkModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  MetadataPlatform f0 = MetadataPlatform.unknown;
  String f1 = '';
  String? f2;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = switch (reader.readVarint()) {
          0 => MetadataPlatform.ANILIST,
          1 => MetadataPlatform.MYANIMELIST,
          2 => MetadataPlatform.ANIDB,
          _ => MetadataPlatform.unknown,
        };
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readString();
      default:
        reader.skip(wire);
    }
  }
  return MetadataLinkModel(f0, f1, f2);
}

MetadataLinkModel _$MetadataLinkModelFromCbor(Uint8List bytes) =>
    _$MetadataLinkModelReadCbor(CborReader(bytes));

MetadataLinkModel _$MetadataLinkModelReadCbor(CborReader reader) {
  MetadataPlatform f0 = MetadataPlatform.unknown;
  String f1 = '';
  String? f2;
  reader.readMap((key) {
    switch (key) {
      case 'platform':
        f0 = switch (reader.readString()) {
          'ANILIST' => MetadataPlatform.ANILIST,
          'MYANIMELIST' => MetadataPlatform.MYANIMELIST,
          'ANIDB' => MetadataPlatform.ANIDB,
          _ => MetadataPlatform.unknown,
        };
      case 'platformId':
        f1 = reader.readString();
      case 'platformAnimeId':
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
  return MetadataLinkModel(f0, f1, f2);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

MetadataLinkModel _$MetadataLinkModelFromJson(Map<String, dynamic> json) =>
    MetadataLinkModel(
      $enumDecode(
        _$MetadataPlatformEnumMap,
        json['platform'],
        unknownValue: MetadataPlatform.unknown,
      ),
      json['platformId'] as String,
      json['platformAnimeId'] as String?,
    );

const _$MetadataPlatformEnumMap = {
  MetadataPlatform.ANILIST: 'ANILIST',
  MetadataPlatform.MYANIMELIST: 'MYANIMELIST',
  MetadataPlatform.ANIDB: 'ANIDB',
  MetadataPlatform.unknown: 'unknown',
};
