// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'token_pair_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

TokenPairModel _$TokenPairModelFromProtobuf(Uint8List bytes) =>
    _$TokenPairModelReadProtobuf(ProtobufReader(bytes), bytes.length);

TokenPairModel _$TokenPairModelReadProtobuf(ProtobufReader reader, int end) {
  String f0 = '';
  String f1 = '';
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = reader.readString();
      default:
        reader.skip(wire);
    }
  }
  return TokenPairModel(accessToken: f0, refreshToken: f1);
}

TokenPairModel _$TokenPairModelFromCbor(Uint8List bytes) =>
    _$TokenPairModelReadCbor(CborReader(bytes));

TokenPairModel _$TokenPairModelReadCbor(CborReader reader) {
  String f0 = '';
  String f1 = '';
  reader.readMap((key) {
    switch (key) {
      case 'accessToken':
        f0 = reader.readString();
      case 'refreshToken':
        f1 = reader.readString();
      default:
        reader.skip();
    }
  });
  return TokenPairModel(accessToken: f0, refreshToken: f1);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

TokenPairModel _$TokenPairModelFromJson(Map<String, dynamic> json) =>
    TokenPairModel(
      accessToken: json['accessToken'] as String,
      refreshToken: json['refreshToken'] as String,
    );
