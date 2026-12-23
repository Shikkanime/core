// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'paged_result.dart';

// **************************************************************************
// BinarySerializableGenerator
// **************************************************************************

PagedResult<T> _$PagedResultFromProtobuf<T>(
  Uint8List bytes,
  T Function(Uint8List) fromProtobufT,
) => _$PagedResultReadProtobuf<T>(
  ProtobufReader(bytes),
  bytes.length,
  fromProtobufT,
);

PagedResult<T> _$PagedResultReadProtobuf<T>(
  ProtobufReader reader,
  int end,
  T Function(Uint8List) fromProtobufT,
) {
  final f0 = <T>[];
  int f1 = 0;
  int f2 = 0;
  int f3 = 0;
  int f4 = 0;
  while (reader.offset < end) {
    final key = reader.readVarint();
    final wire = key & 7;
    switch (key >> 3) {
      case 1:
        f0.add(fromProtobufT(reader.readBytesView()));
      case 2:
        f1 = reader.readVarint();
      case 3:
        f2 = reader.readVarint();
      case 4:
        f3 = reader.readVarint();
      case 5:
        f4 = reader.readVarint();
      default:
        reader.skip(wire);
    }
  }
  return PagedResult(
    data: f0,
    page: f1,
    size: f2,
    totalPages: f3,
    totalElements: f4,
  );
}

PagedResult<T> _$PagedResultFromCbor<T>(
  Uint8List bytes,
  T Function(Uint8List) fromCborT,
) => _$PagedResultReadCbor<T>(CborReader(bytes), fromCborT);

PagedResult<T> _$PagedResultReadCbor<T>(
  CborReader reader,
  T Function(Uint8List) fromCborT,
) {
  final f0 = <T>[];
  int f1 = 0;
  int f2 = 0;
  int f3 = 0;
  int f4 = 0;
  reader.readMap((key) {
    switch (key) {
      case 'data':
        reader.readArray(() => f0.add(fromCborT(reader.readRawItemView())));
      case 'page':
        f1 = reader.readInt();
      case 'size':
        f2 = reader.readInt();
      case 'totalPages':
        f3 = reader.readInt();
      case 'totalElements':
        f4 = reader.readInt();
      default:
        reader.skip();
    }
  });
  return PagedResult(
    data: f0,
    page: f1,
    size: f2,
    totalPages: f3,
    totalElements: f4,
  );
}
