// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'admin_auth_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

AdminAuthModel _$AdminAuthModelFromProtobuf(Uint8List bytes) =>
    _$AdminAuthModelReadProtobuf(ProtobufReader(bytes), bytes.length);

AdminAuthModel _$AdminAuthModelReadProtobuf(ProtobufReader reader, int end) {
  AdminUserModel? f0;
  String f1 = '';
  String f2 = '';
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = AdminUserModel.fromProtobuf(reader.readBytesView());
      case 2:
        f1 = reader.readString();
      case 3:
        f2 = reader.readString();
      default:
        reader.skip(wire);
    }
  }
  return AdminAuthModel(
    user: f0 ?? (throw const FormatException('Missing required field "user"')),
    accessToken: f1,
    refreshToken: f2,
  );
}

AdminAuthModel _$AdminAuthModelFromCbor(Uint8List bytes) =>
    _$AdminAuthModelReadCbor(CborReader(bytes));

AdminAuthModel _$AdminAuthModelReadCbor(CborReader reader) {
  AdminUserModel? f0;
  String f1 = '';
  String f2 = '';
  reader.readMap((key) {
    switch (key) {
      case 'user':
        f0 = AdminUserModel.fromCbor(reader.readRawItemView());
      case 'accessToken':
        f1 = reader.readString();
      case 'refreshToken':
        f2 = reader.readString();
      default:
        reader.skip();
    }
  });
  return AdminAuthModel(
    user: f0 ?? (throw const FormatException('Missing required field "user"')),
    accessToken: f1,
    refreshToken: f2,
  );
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

AdminAuthModel _$AdminAuthModelFromJson(Map<String, dynamic> json) =>
    AdminAuthModel(
      user: AdminUserModel.fromJson(json['user'] as Map<String, dynamic>),
      accessToken: json['accessToken'] as String,
      refreshToken: json['refreshToken'] as String,
    );
