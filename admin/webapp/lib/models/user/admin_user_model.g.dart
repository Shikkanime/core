// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'admin_user_model.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

AdminUserModel _$AdminUserModelFromProtobuf(Uint8List bytes) =>
    _$AdminUserModelReadProtobuf(ProtobufReader(bytes), bytes.length);

AdminUserModel _$AdminUserModelReadProtobuf(ProtobufReader reader, int end) {
  String f0 = '';
  String? f1;
  final f2 = <UserRole>[];
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0 = reader.readString();
      case 2:
        f1 = reader.readString();
      case 3:
        if (wire == 2) {
          final packedEnd = reader.pushLimit();
          while (reader.offset < packedEnd) {
            f2.add(switch (reader.readVarint()) {
              0 => UserRole.ADMIN,
              _ => UserRole.unknown,
            });
          }
        } else {
          f2.add(switch (reader.readVarint()) {
            0 => UserRole.ADMIN,
            _ => UserRole.unknown,
          });
        }
      default:
        reader.skip(wire);
    }
  }
  return AdminUserModel(id: f0, username: f1, roles: f2);
}

AdminUserModel _$AdminUserModelFromCbor(Uint8List bytes) =>
    _$AdminUserModelReadCbor(CborReader(bytes));

AdminUserModel _$AdminUserModelReadCbor(CborReader reader) {
  String f0 = '';
  String? f1;
  final f2 = <UserRole>[];
  reader.readMap((key) {
    switch (key) {
      case 'id':
        f0 = reader.readString();
      case 'username':
        if (reader.peekIsNull()) {
          reader.readNull();
          f1 = null;
        } else {
          f1 = reader.readString();
        }
      case 'roles':
        reader.readArray(
          () => f2.add(switch (reader.readString()) {
            'ADMIN' => UserRole.ADMIN,
            _ => UserRole.unknown,
          }),
        );
      default:
        reader.skip();
    }
  });
  return AdminUserModel(id: f0, username: f1, roles: f2);
}

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

AdminUserModel _$AdminUserModelFromJson(Map<String, dynamic> json) =>
    AdminUserModel(
      id: json['id'] as String,
      username: json['username'] as String?,
      roles:
          (json['roles'] as List<dynamic>?)
              ?.map(
                (e) => $enumDecode(
                  _$UserRoleEnumMap,
                  e,
                  unknownValue: UserRole.unknown,
                ),
              )
              .toList() ??
          [],
    );

const _$UserRoleEnumMap = {
  UserRole.ADMIN: 'ADMIN',
  UserRole.unknown: 'unknown',
};
