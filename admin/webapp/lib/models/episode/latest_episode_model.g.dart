// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'latest_episode_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

LatestEpisodeModel _$LatestEpisodeModelFromProtobuf(Uint8List bytes) =>
    _$LatestEpisodeModelReadProtobuf(ProtobufReader(bytes), bytes.length);

LatestEpisodeModel _$LatestEpisodeModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  String f0 = '';
  String f1 = '';
  String f2 = '';
  int f3 = 0;
  EpisodeType f4 = EpisodeType.unknown;
  int f5 = 0;
  DateTime f6 = DateTime.fromMillisecondsSinceEpoch(0);
  String? f7;
  int f8 = 0;
  int f9 = 0;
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
        f3 = reader.readVarint();
      case 5:
        f4 = switch (reader.readVarint()) {
          0 => EpisodeType.EPISODE,
          1 => EpisodeType.FILM,
          2 => EpisodeType.SPECIAL,
          3 => EpisodeType.SUMMARY,
          4 => EpisodeType.SPIN_OFF,
          _ => EpisodeType.unknown,
        };
      case 6:
        f5 = reader.readVarint();
      case 7:
        f6 = reader.readDateTime();
      case 8:
        f7 = reader.readString();
      case 9:
        f8 = reader.readVarint();
      case 10:
        f9 = reader.readVarint();
      default:
        reader.skip(wire);
    }
  }
  return LatestEpisodeModel(f0, f1, f2, f3, f4, f5, f6, f7, f8, f9);
}

LatestEpisodeModel _$LatestEpisodeModelFromCbor(Uint8List bytes) =>
    _$LatestEpisodeModelReadCbor(CborReader(bytes));

LatestEpisodeModel _$LatestEpisodeModelReadCbor(CborReader reader) {
  String f0 = '';
  String f1 = '';
  String f2 = '';
  int f3 = 0;
  EpisodeType f4 = EpisodeType.unknown;
  int f5 = 0;
  DateTime f6 = DateTime.fromMillisecondsSinceEpoch(0);
  String? f7;
  int f8 = 0;
  int f9 = 0;
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'animeId':
        f1 = reader.readString();
      case 'animeTitle':
        f2 = reader.readString();
      case 'season':
        f3 = reader.readInt();
      case 'episodeType':
        f4 = switch (reader.readString()) {
          'EPISODE' => EpisodeType.EPISODE,
          'FILM' => EpisodeType.FILM,
          'SPECIAL' => EpisodeType.SPECIAL,
          'SUMMARY' => EpisodeType.SUMMARY,
          'SPIN_OFF' => EpisodeType.SPIN_OFF,
          _ => EpisodeType.unknown,
        };
      case 'number':
        f5 = reader.readInt();
      case 'releaseDateTime':
        f6 = reader.readDateTime();
      case 'title':
        if (reader.peekIsNull()) {
          reader.readNull();
          f7 = null;
        } else {
          f7 = reader.readString();
        }
      case 'releaseCount':
        f8 = reader.readInt();
      case 'localizationCount':
        f9 = reader.readInt();
      default:
        reader.skip();
    }
  });
  return LatestEpisodeModel(f0, f1, f2, f3, f4, f5, f6, f7, f8, f9);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

LatestEpisodeModel _$LatestEpisodeModelFromJson(Map<String, dynamic> json) =>
    LatestEpisodeModel(
      json['id'] as String,
      json['animeId'] as String,
      json['animeTitle'] as String,
      (json['season'] as num).toInt(),
      $enumDecode(
        _$EpisodeTypeEnumMap,
        json['episodeType'],
        unknownValue: EpisodeType.unknown,
      ),
      (json['number'] as num).toInt(),
      DateTime.parse(json['releaseDateTime'] as String),
      json['title'] as String?,
      (json['releaseCount'] as num).toInt(),
      (json['localizationCount'] as num).toInt(),
    );

const _$EpisodeTypeEnumMap = {
  EpisodeType.EPISODE: 'EPISODE',
  EpisodeType.FILM: 'FILM',
  EpisodeType.SPECIAL: 'SPECIAL',
  EpisodeType.SUMMARY: 'SUMMARY',
  EpisodeType.SPIN_OFF: 'SPIN_OFF',
  EpisodeType.unknown: 'unknown',
};
