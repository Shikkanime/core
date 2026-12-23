// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'episode_localization_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

EpisodeLocalizationModel _$EpisodeLocalizationModelFromProtobuf(
  Uint8List bytes,
) =>
    _$EpisodeLocalizationModelReadProtobuf(ProtobufReader(bytes), bytes.length);

EpisodeLocalizationModel _$EpisodeLocalizationModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  ContentLocale f0 = ContentLocale.unknown;
  String? f1;
  String? f2;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = switch (reader.readVarint()) {
          0 => ContentLocale.JA_JP,
          1 => ContentLocale.EN_US,
          2 => ContentLocale.FR_FR,
          3 => ContentLocale.FR_BE,
          4 => ContentLocale.FR_LU,
          5 => ContentLocale.FR_CH,
          6 => ContentLocale.CA_AD,
          7 => ContentLocale.FR_MC,
          8 => ContentLocale.DE_DE,
          9 => ContentLocale.PL_PL,
          10 => ContentLocale.ZH_CN,
          11 => ContentLocale.KO_KR,
          _ => ContentLocale.unknown,
        };
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readString();
      default:
        reader.skip(wire);
    }
  }
  return EpisodeLocalizationModel(f0, f1, f2);
}

EpisodeLocalizationModel _$EpisodeLocalizationModelFromCbor(Uint8List bytes) =>
    _$EpisodeLocalizationModelReadCbor(CborReader(bytes));

EpisodeLocalizationModel _$EpisodeLocalizationModelReadCbor(CborReader reader) {
  ContentLocale f0 = ContentLocale.unknown;
  String? f1;
  String? f2;
  reader.readMap((key) {
    switch (key) {
      case 'locale':
        f0 = switch (reader.readString()) {
          'JA_JP' => ContentLocale.JA_JP,
          'EN_US' => ContentLocale.EN_US,
          'FR_FR' => ContentLocale.FR_FR,
          'FR_BE' => ContentLocale.FR_BE,
          'FR_LU' => ContentLocale.FR_LU,
          'FR_CH' => ContentLocale.FR_CH,
          'CA_AD' => ContentLocale.CA_AD,
          'FR_MC' => ContentLocale.FR_MC,
          'DE_DE' => ContentLocale.DE_DE,
          'PL_PL' => ContentLocale.PL_PL,
          'ZH_CN' => ContentLocale.ZH_CN,
          'KO_KR' => ContentLocale.KO_KR,
          _ => ContentLocale.unknown,
        };
      case 'title':
        if (reader.peekIsNull()) {
          reader.readNull();
          f1 = null;
        } else {
          f1 = reader.readString();
        }
      case 'description':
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
  return EpisodeLocalizationModel(f0, f1, f2);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

EpisodeLocalizationModel _$EpisodeLocalizationModelFromJson(
  Map<String, dynamic> json,
) => EpisodeLocalizationModel(
  $enumDecode(
    _$ContentLocaleEnumMap,
    json['locale'],
    unknownValue: ContentLocale.unknown,
  ),
  json['title'] as String?,
  json['description'] as String?,
);

const _$ContentLocaleEnumMap = {
  ContentLocale.JA_JP: 'JA_JP',
  ContentLocale.EN_US: 'EN_US',
  ContentLocale.FR_FR: 'FR_FR',
  ContentLocale.FR_BE: 'FR_BE',
  ContentLocale.FR_LU: 'FR_LU',
  ContentLocale.FR_CH: 'FR_CH',
  ContentLocale.CA_AD: 'CA_AD',
  ContentLocale.FR_MC: 'FR_MC',
  ContentLocale.DE_DE: 'DE_DE',
  ContentLocale.PL_PL: 'PL_PL',
  ContentLocale.ZH_CN: 'ZH_CN',
  ContentLocale.KO_KR: 'KO_KR',
  ContentLocale.unknown: 'unknown',
};
