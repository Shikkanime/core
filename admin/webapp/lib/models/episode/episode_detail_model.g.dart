// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'episode_detail_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

EpisodeDetailModel _$EpisodeDetailModelFromProtobuf(Uint8List bytes) =>
    _$EpisodeDetailModelReadProtobuf(ProtobufReader(bytes), bytes.length);

EpisodeDetailModel _$EpisodeDetailModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  String f0 = '';
  String? f1;
  int f2 = 0;
  EpisodeType f3 = EpisodeType.unknown;
  int f4 = 0;
  DateTime f5 = DateTime.fromMillisecondsSinceEpoch(0);
  int f6 = 0;
  DateTime? f7;
  DateTime? f8;
  final f9 = <EpisodeLocalizationModel>[];
  final f10 = <EpisodeReleaseModel>[];
  final f11 = <ImageModel>[];
  final f12 = <MetadataLinkModel>[];
  bool f13 = false;
  bool f14 = false;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readVarint();
      case 4:
        f3 = switch (reader.readVarint()) {
          0 => EpisodeType.EPISODE,
          1 => EpisodeType.FILM,
          2 => EpisodeType.SPECIAL,
          3 => EpisodeType.SUMMARY,
          4 => EpisodeType.SPIN_OFF,
          _ => EpisodeType.unknown,
        };
      case 5:
        f4 = reader.readVarint();
      case 6:
        f5 = reader.readDateTime();
      case 7:
        f6 = reader.readVarint();
      case 8:
        f7 = reader.readDateTime();
      case 9:
        f8 = reader.readDateTime();
      case 10:
        f9.add(EpisodeLocalizationModel.fromProtobuf(reader.readBytesView()));
      case 11:
        f10.add(EpisodeReleaseModel.fromProtobuf(reader.readBytesView()));
      case 12:
        f11.add(ImageModel.fromProtobuf(reader.readBytesView()));
      case 13:
        f12.add(MetadataLinkModel.fromProtobuf(reader.readBytesView()));
      case 14:
        f13 = reader.readBool();
      case 15:
        f14 = reader.readBool();
      default:
        reader.skip(wire);
    }
  }
  return EpisodeDetailModel(
    f0,
    f1,
    f2,
    f3,
    f4,
    f5,
    f6,
    f7,
    f8,
    f9,
    f10,
    f11,
    f12,
    manualReleaseDate: f13,
    releaseDateOutOfSync: f14,
  );
}

EpisodeDetailModel _$EpisodeDetailModelFromCbor(Uint8List bytes) =>
    _$EpisodeDetailModelReadCbor(CborReader(bytes));

EpisodeDetailModel _$EpisodeDetailModelReadCbor(CborReader reader) {
  String f0 = '';
  String? f1;
  int f2 = 0;
  EpisodeType f3 = EpisodeType.unknown;
  int f4 = 0;
  DateTime f5 = DateTime.fromMillisecondsSinceEpoch(0);
  int f6 = 0;
  DateTime? f7;
  DateTime? f8;
  final f9 = <EpisodeLocalizationModel>[];
  final f10 = <EpisodeReleaseModel>[];
  final f11 = <ImageModel>[];
  final f12 = <MetadataLinkModel>[];
  bool f13 = false;
  bool f14 = false;
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'animeId':
        if (reader.peekIsNull()) {
          reader.readNull();
          f1 = null;
        } else {
          f1 = reader.readString();
        }
      case 'season':
        f2 = reader.readInt();
      case 'episodeType':
        f3 = switch (reader.readString()) {
          'EPISODE' => EpisodeType.EPISODE,
          'FILM' => EpisodeType.FILM,
          'SPECIAL' => EpisodeType.SPECIAL,
          'SUMMARY' => EpisodeType.SUMMARY,
          'SPIN_OFF' => EpisodeType.SPIN_OFF,
          _ => EpisodeType.unknown,
        };
      case 'number':
        f4 = reader.readInt();
      case 'releaseDateTime':
        f5 = reader.readDateTime();
      case 'duration':
        f6 = reader.readInt();
      case 'createdAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f7 = null;
        } else {
          f7 = reader.readDateTime();
        }
      case 'updatedAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f8 = null;
        } else {
          f8 = reader.readDateTime();
        }
      case 'localizations':
        reader.readArray(
          () => f9.add(
            EpisodeLocalizationModel.fromCbor(reader.readRawItemView()),
          ),
        );
      case 'releases':
        reader.readArray(
          () => f10.add(EpisodeReleaseModel.fromCbor(reader.readRawItemView())),
        );
      case 'images':
        reader.readArray(
          () => f11.add(ImageModel.fromCbor(reader.readRawItemView())),
        );
      case 'metadataLinks':
        reader.readArray(
          () => f12.add(MetadataLinkModel.fromCbor(reader.readRawItemView())),
        );
      case 'manualReleaseDate':
        f13 = reader.readBool();
      case 'releaseDateOutOfSync':
        f14 = reader.readBool();
      default:
        reader.skip();
    }
  });
  return EpisodeDetailModel(
    f0,
    f1,
    f2,
    f3,
    f4,
    f5,
    f6,
    f7,
    f8,
    f9,
    f10,
    f11,
    f12,
    manualReleaseDate: f13,
    releaseDateOutOfSync: f14,
  );
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

EpisodeDetailModel _$EpisodeDetailModelFromJson(
  Map<String, dynamic> json,
) => EpisodeDetailModel(
  json['id'] as String,
  json['animeId'] as String?,
  (json['season'] as num).toInt(),
  $enumDecode(
    _$EpisodeTypeEnumMap,
    json['episodeType'],
    unknownValue: EpisodeType.unknown,
  ),
  (json['number'] as num).toInt(),
  DateTime.parse(json['releaseDateTime'] as String),
  (json['duration'] as num).toInt(),
  json['createdAt'] == null
      ? null
      : DateTime.parse(json['createdAt'] as String),
  json['updatedAt'] == null
      ? null
      : DateTime.parse(json['updatedAt'] as String),
  (json['localizations'] as List<dynamic>)
      .map((e) => EpisodeLocalizationModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['releases'] as List<dynamic>)
      .map((e) => EpisodeReleaseModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['images'] as List<dynamic>)
      .map((e) => ImageModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['metadataLinks'] as List<dynamic>?)
          ?.map((e) => MetadataLinkModel.fromJson(e as Map<String, dynamic>))
          .toList() ??
      [],
  manualReleaseDate: json['manualReleaseDate'] as bool? ?? false,
  releaseDateOutOfSync: json['releaseDateOutOfSync'] as bool? ?? false,
);

const _$EpisodeTypeEnumMap = {
  EpisodeType.EPISODE: 'EPISODE',
  EpisodeType.FILM: 'FILM',
  EpisodeType.SPECIAL: 'SPECIAL',
  EpisodeType.SUMMARY: 'SUMMARY',
  EpisodeType.SPIN_OFF: 'SPIN_OFF',
  EpisodeType.unknown: 'unknown',
};
