// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'episode_summary_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

EpisodeSummaryModel _$EpisodeSummaryModelFromProtobuf(Uint8List bytes) =>
    _$EpisodeSummaryModelReadProtobuf(ProtobufReader(bytes), bytes.length);

EpisodeSummaryModel _$EpisodeSummaryModelReadProtobuf(
  ProtobufReader reader,
  int end,
) {
  String f0 = '';
  int f1 = 0;
  EpisodeType f2 = EpisodeType.unknown;
  int f3 = 0;
  DateTime f4 = DateTime.fromMillisecondsSinceEpoch(0);
  int f5 = 0;
  String? f6;
  int f7 = 0;
  int f8 = 0;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = reader.readVarint();
      case 3:
        f2 = switch (reader.readVarint()) {
          0 => EpisodeType.EPISODE,
          1 => EpisodeType.FILM,
          2 => EpisodeType.SPECIAL,
          3 => EpisodeType.SUMMARY,
          4 => EpisodeType.SPIN_OFF,
          _ => EpisodeType.unknown,
        };
      case 4:
        f3 = reader.readVarint();
      case 5:
        f4 = reader.readDateTime();
      case 6:
        f5 = reader.readVarint();
      case 7:
        f6 = reader.readString();
      case 8:
        f7 = reader.readVarint();
      case 9:
        f8 = reader.readVarint();
      default:
        reader.skip(wire);
    }
  }
  return EpisodeSummaryModel(f0, f1, f2, f3, f4, f5, f6, f7, f8);
}

EpisodeSummaryModel _$EpisodeSummaryModelFromCbor(Uint8List bytes) =>
    _$EpisodeSummaryModelReadCbor(CborReader(bytes));

EpisodeSummaryModel _$EpisodeSummaryModelReadCbor(CborReader reader) {
  String f0 = '';
  int f1 = 0;
  EpisodeType f2 = EpisodeType.unknown;
  int f3 = 0;
  DateTime f4 = DateTime.fromMillisecondsSinceEpoch(0);
  int f5 = 0;
  String? f6;
  int f7 = 0;
  int f8 = 0;
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'season':
        f1 = reader.readInt();
      case 'episodeType':
        f2 = switch (reader.readString()) {
          'EPISODE' => EpisodeType.EPISODE,
          'FILM' => EpisodeType.FILM,
          'SPECIAL' => EpisodeType.SPECIAL,
          'SUMMARY' => EpisodeType.SUMMARY,
          'SPIN_OFF' => EpisodeType.SPIN_OFF,
          _ => EpisodeType.unknown,
        };
      case 'number':
        f3 = reader.readInt();
      case 'releaseDateTime':
        f4 = reader.readDateTime();
      case 'duration':
        f5 = reader.readInt();
      case 'title':
        if (reader.peekIsNull()) {
          reader.readNull();
          f6 = null;
        } else {
          f6 = reader.readString();
        }
      case 'releaseCount':
        f7 = reader.readInt();
      case 'localizationCount':
        f8 = reader.readInt();
      default:
        reader.skip();
    }
  });
  return EpisodeSummaryModel(f0, f1, f2, f3, f4, f5, f6, f7, f8);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

EpisodeSummaryModel _$EpisodeSummaryModelFromJson(Map<String, dynamic> json) =>
    EpisodeSummaryModel(
      json['id'] as String,
      (json['season'] as num).toInt(),
      $enumDecode(
        _$EpisodeTypeEnumMap,
        json['episodeType'],
        unknownValue: EpisodeType.unknown,
      ),
      (json['number'] as num).toInt(),
      DateTime.parse(json['releaseDateTime'] as String),
      (json['duration'] as num).toInt(),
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
