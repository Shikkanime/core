// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'anime_detail_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

AnimeDetailModel _$AnimeDetailModelFromProtobuf(Uint8List bytes) =>
    _$AnimeDetailModelReadProtobuf(ProtobufReader(bytes), bytes.length);

AnimeDetailModel _$AnimeDetailModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  String f0 = '';
  String f1 = '';
  DateTime? f2;
  DateTime? f3;
  final f4 = <AnimeLocalizationModel>[];
  final f5 = <AnimePlatformModel>[];
  final f6 = <ImageModel>[];
  final f7 = <MetadataLinkModel>[];
  AgeRating? f8;
  final f9 = <Genre>[];
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readDateTime();
      case 4:
        f3 = reader.readDateTime();
      case 5:
        f4.add(AnimeLocalizationModel.fromProtobuf(reader.readBytesView()));
      case 6:
        f5.add(AnimePlatformModel.fromProtobuf(reader.readBytesView()));
      case 7:
        f6.add(ImageModel.fromProtobuf(reader.readBytesView()));
      case 8:
        f7.add(MetadataLinkModel.fromProtobuf(reader.readBytesView()));
      case 9:
        f8 = switch (reader.readVarint()) {
          0 => AgeRating.ALL,
          1 => AgeRating.AGE_10,
          2 => AgeRating.AGE_12,
          3 => AgeRating.AGE_16,
          4 => AgeRating.AGE_18,
          _ => AgeRating.unknown,
        };
      case 10:
        if (wire == 2) {
          final packedEnd = reader.pushLimit();
          while (reader.offset < packedEnd) {
            f9.add(switch (reader.readVarint()) {
              0 => Genre.ACTION,
              1 => Genre.ADVENTURE,
              2 => Genre.COMEDY,
              3 => Genre.DRAMA,
              4 => Genre.ECCHI,
              5 => Genre.FANTASY,
              6 => Genre.HAREM,
              7 => Genre.HISTORICAL,
              8 => Genre.HORROR,
              9 => Genre.ISEKAI,
              10 => Genre.JOSEI,
              11 => Genre.KIDS,
              12 => Genre.MARTIAL_ARTS,
              13 => Genre.MECHA,
              14 => Genre.MILITARY,
              15 => Genre.MUSIC,
              16 => Genre.MYSTERY,
              17 => Genre.PSYCHOLOGICAL,
              18 => Genre.ROMANCE,
              19 => Genre.SCHOOL,
              20 => Genre.SCI_FI,
              21 => Genre.SEINEN,
              22 => Genre.SHOJO,
              23 => Genre.SHONEN,
              24 => Genre.SLICE_OF_LIFE,
              25 => Genre.SPORTS,
              26 => Genre.SUPERNATURAL,
              27 => Genre.THRILLER,
              _ => Genre.unknown,
            });
          }
        } else {
          f9.add(switch (reader.readVarint()) {
            0 => Genre.ACTION,
            1 => Genre.ADVENTURE,
            2 => Genre.COMEDY,
            3 => Genre.DRAMA,
            4 => Genre.ECCHI,
            5 => Genre.FANTASY,
            6 => Genre.HAREM,
            7 => Genre.HISTORICAL,
            8 => Genre.HORROR,
            9 => Genre.ISEKAI,
            10 => Genre.JOSEI,
            11 => Genre.KIDS,
            12 => Genre.MARTIAL_ARTS,
            13 => Genre.MECHA,
            14 => Genre.MILITARY,
            15 => Genre.MUSIC,
            16 => Genre.MYSTERY,
            17 => Genre.PSYCHOLOGICAL,
            18 => Genre.ROMANCE,
            19 => Genre.SCHOOL,
            20 => Genre.SCI_FI,
            21 => Genre.SEINEN,
            22 => Genre.SHOJO,
            23 => Genre.SHONEN,
            24 => Genre.SLICE_OF_LIFE,
            25 => Genre.SPORTS,
            26 => Genre.SUPERNATURAL,
            27 => Genre.THRILLER,
            _ => Genre.unknown,
          });
        }
      default:
        reader.skip(wire);
    }
  }
  return AnimeDetailModel(f0, f1, f2, f3, f4, f5, f6, f7, f8, f9);
}

AnimeDetailModel _$AnimeDetailModelFromCbor(Uint8List bytes) =>
    _$AnimeDetailModelReadCbor(CborReader(bytes));

AnimeDetailModel _$AnimeDetailModelReadCbor(CborReader reader) {
  String f0 = '';
  String f1 = '';
  DateTime? f2;
  DateTime? f3;
  final f4 = <AnimeLocalizationModel>[];
  final f5 = <AnimePlatformModel>[];
  final f6 = <ImageModel>[];
  final f7 = <MetadataLinkModel>[];
  AgeRating? f8;
  final f9 = <Genre>[];
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'normalizedTitle':
        f1 = reader.readString();
      case 'createdAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f2 = null;
        } else {
          f2 = reader.readDateTime();
        }
      case 'updatedAt':
        if (reader.peekIsNull()) {
          reader.readNull();
          f3 = null;
        } else {
          f3 = reader.readDateTime();
        }
      case 'localizations':
        reader.readArray(
          () =>
              f4.add(AnimeLocalizationModel.fromCbor(reader.readRawItemView())),
        );
      case 'platforms':
        reader.readArray(
          () => f5.add(AnimePlatformModel.fromCbor(reader.readRawItemView())),
        );
      case 'images':
        reader.readArray(
          () => f6.add(ImageModel.fromCbor(reader.readRawItemView())),
        );
      case 'metadataLinks':
        reader.readArray(
          () => f7.add(MetadataLinkModel.fromCbor(reader.readRawItemView())),
        );
      case 'ageRating':
        if (reader.peekIsNull()) {
          reader.readNull();
          f8 = null;
        } else {
          f8 = switch (reader.readString()) {
            'ALL' => AgeRating.ALL,
            'AGE_10' => AgeRating.AGE_10,
            'AGE_12' => AgeRating.AGE_12,
            'AGE_16' => AgeRating.AGE_16,
            'AGE_18' => AgeRating.AGE_18,
            _ => AgeRating.unknown,
          };
        }
      case 'genres':
        reader.readArray(
          () => f9.add(switch (reader.readString()) {
            'ACTION' => Genre.ACTION,
            'ADVENTURE' => Genre.ADVENTURE,
            'COMEDY' => Genre.COMEDY,
            'DRAMA' => Genre.DRAMA,
            'ECCHI' => Genre.ECCHI,
            'FANTASY' => Genre.FANTASY,
            'HAREM' => Genre.HAREM,
            'HISTORICAL' => Genre.HISTORICAL,
            'HORROR' => Genre.HORROR,
            'ISEKAI' => Genre.ISEKAI,
            'JOSEI' => Genre.JOSEI,
            'KIDS' => Genre.KIDS,
            'MARTIAL_ARTS' => Genre.MARTIAL_ARTS,
            'MECHA' => Genre.MECHA,
            'MILITARY' => Genre.MILITARY,
            'MUSIC' => Genre.MUSIC,
            'MYSTERY' => Genre.MYSTERY,
            'PSYCHOLOGICAL' => Genre.PSYCHOLOGICAL,
            'ROMANCE' => Genre.ROMANCE,
            'SCHOOL' => Genre.SCHOOL,
            'SCI_FI' => Genre.SCI_FI,
            'SEINEN' => Genre.SEINEN,
            'SHOJO' => Genre.SHOJO,
            'SHONEN' => Genre.SHONEN,
            'SLICE_OF_LIFE' => Genre.SLICE_OF_LIFE,
            'SPORTS' => Genre.SPORTS,
            'SUPERNATURAL' => Genre.SUPERNATURAL,
            'THRILLER' => Genre.THRILLER,
            _ => Genre.unknown,
          }),
        );
      default:
        reader.skip();
    }
  });
  return AnimeDetailModel(f0, f1, f2, f3, f4, f5, f6, f7, f8, f9);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

AnimeDetailModel _$AnimeDetailModelFromJson(
  Map<String, dynamic> json,
) => AnimeDetailModel(
  json['id'] as String,
  json['normalizedTitle'] as String,
  json['createdAt'] == null
      ? null
      : DateTime.parse(json['createdAt'] as String),
  json['updatedAt'] == null
      ? null
      : DateTime.parse(json['updatedAt'] as String),
  (json['localizations'] as List<dynamic>)
      .map((e) => AnimeLocalizationModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['platforms'] as List<dynamic>)
      .map((e) => AnimePlatformModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['images'] as List<dynamic>)
      .map((e) => ImageModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['metadataLinks'] as List<dynamic>?)
          ?.map((e) => MetadataLinkModel.fromJson(e as Map<String, dynamic>))
          .toList() ??
      [],
  $enumDecodeNullable(
    _$AgeRatingEnumMap,
    json['ageRating'],
    unknownValue: AgeRating.unknown,
  ),
  (json['genres'] as List<dynamic>?)
          ?.map(
            (e) => $enumDecode(_$GenreEnumMap, e, unknownValue: Genre.unknown),
          )
          .toList() ??
      [],
);

const _$AgeRatingEnumMap = {
  AgeRating.ALL: 'ALL',
  AgeRating.AGE_10: 'AGE_10',
  AgeRating.AGE_12: 'AGE_12',
  AgeRating.AGE_16: 'AGE_16',
  AgeRating.AGE_18: 'AGE_18',
  AgeRating.unknown: 'unknown',
};

const _$GenreEnumMap = {
  Genre.ACTION: 'ACTION',
  Genre.ADVENTURE: 'ADVENTURE',
  Genre.COMEDY: 'COMEDY',
  Genre.DRAMA: 'DRAMA',
  Genre.ECCHI: 'ECCHI',
  Genre.FANTASY: 'FANTASY',
  Genre.HAREM: 'HAREM',
  Genre.HISTORICAL: 'HISTORICAL',
  Genre.HORROR: 'HORROR',
  Genre.ISEKAI: 'ISEKAI',
  Genre.JOSEI: 'JOSEI',
  Genre.KIDS: 'KIDS',
  Genre.MARTIAL_ARTS: 'MARTIAL_ARTS',
  Genre.MECHA: 'MECHA',
  Genre.MILITARY: 'MILITARY',
  Genre.MUSIC: 'MUSIC',
  Genre.MYSTERY: 'MYSTERY',
  Genre.PSYCHOLOGICAL: 'PSYCHOLOGICAL',
  Genre.ROMANCE: 'ROMANCE',
  Genre.SCHOOL: 'SCHOOL',
  Genre.SCI_FI: 'SCI_FI',
  Genre.SEINEN: 'SEINEN',
  Genre.SHOJO: 'SHOJO',
  Genre.SHONEN: 'SHONEN',
  Genre.SLICE_OF_LIFE: 'SLICE_OF_LIFE',
  Genre.SPORTS: 'SPORTS',
  Genre.SUPERNATURAL: 'SUPERNATURAL',
  Genre.THRILLER: 'THRILLER',
  Genre.unknown: 'unknown',
};
