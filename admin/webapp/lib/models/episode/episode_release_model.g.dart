// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'episode_release_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

EpisodeReleaseModel _$EpisodeReleaseModelFromProtobuf(Uint8List bytes) =>
    _$EpisodeReleaseModelReadProtobuf(ProtobufReader(bytes), bytes.length);

EpisodeReleaseModel _$EpisodeReleaseModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  Platform f0 = Platform.unknown;
  String f1 = '';
  String f2 = '';
  ContentLocale f3 = ContentLocale.unknown;
  bool f4 = false;
  DateTime f5 = DateTime.fromMillisecondsSinceEpoch(0);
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
      case 4:
        f3 = switch (reader.readVarint()) {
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
      case 5:
        f4 = reader.readBool();
      case 6:
        f5 = reader.readDateTime();
      default:
        reader.skip(wire);
    }
  }
  return EpisodeReleaseModel(f0, f1, f2, f3, f4, f5);
}

EpisodeReleaseModel _$EpisodeReleaseModelFromCbor(Uint8List bytes) =>
    _$EpisodeReleaseModelReadCbor(CborReader(bytes));

EpisodeReleaseModel _$EpisodeReleaseModelReadCbor(CborReader reader) {
  Platform f0 = Platform.unknown;
  String f1 = '';
  String f2 = '';
  ContentLocale f3 = ContentLocale.unknown;
  bool f4 = false;
  DateTime f5 = DateTime.fromMillisecondsSinceEpoch(0);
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
        f2 = reader.readString();
      case 'audioLocale':
        f3 = switch (reader.readString()) {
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
      case 'uncensored':
        f4 = reader.readBool();
      case 'releaseDateTime':
        f5 = reader.readDateTime();
      default:
        reader.skip();
    }
  });
  return EpisodeReleaseModel(f0, f1, f2, f3, f4, f5);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

EpisodeReleaseModel _$EpisodeReleaseModelFromJson(Map<String, dynamic> json) =>
    EpisodeReleaseModel(
      $enumDecode(
        _$PlatformEnumMap,
        json['platform'],
        unknownValue: Platform.unknown,
      ),
      json['platformId'] as String,
      json['url'] as String,
      $enumDecode(
        _$ContentLocaleEnumMap,
        json['audioLocale'],
        unknownValue: ContentLocale.unknown,
      ),
      json['uncensored'] as bool,
      DateTime.parse(json['releaseDateTime'] as String),
    );

const _$PlatformEnumMap = {
  Platform.ANIMATION_DIGITAL_NETWORK: 'ANIMATION_DIGITAL_NETWORK',
  Platform.CRUNCHYROLL: 'CRUNCHYROLL',
  Platform.DISNEY_PLUS: 'DISNEY_PLUS',
  Platform.NETFLIX: 'NETFLIX',
  Platform.PRIME_VIDEO: 'PRIME_VIDEO',
  Platform.unknown: 'unknown',
};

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
