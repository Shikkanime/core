import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/metadata_platform.dart';

part 'metadata_link_model.g.dart';

/// Link of a stored anime or episode to its entry on an external metadata platform
/// (AniList, MyAnimeList, AniDB).
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class MetadataLinkModel {
  /// External metadata platform hosting the linked entry.
  @JsonKey(unknownEnumValue: MetadataPlatform.unknown)
  final MetadataPlatform platform;

  /// Identifier of the entry on the platform.
  ///
  /// For MyAnimeList episode links this is the composite `"{animeId}/{episodeNumber}"`,
  /// because episode identifiers are only unique inside their anime. For AniDB episode
  /// links it is the episode `eid`.
  final String platformId;

  /// Identifier of the parent anime entry on the platform, for episode links.
  final String? platformAnimeId;

  /// Creates a [MetadataLinkModel] for [platform] with [platformId] and optional [platformAnimeId].
  const MetadataLinkModel(this.platform, this.platformId, this.platformAnimeId);

  /// Decodes a [MetadataLinkModel] from a decoded [json] map.
  factory MetadataLinkModel.fromJson(Map<String, dynamic> json) =>
      _$MetadataLinkModelFromJson(json);

  /// Decodes a [MetadataLinkModel] directly from Protobuf [bytes].
  factory MetadataLinkModel.fromProtobuf(Uint8List bytes) =>
      _$MetadataLinkModelFromProtobuf(bytes);

  /// Decodes a [MetadataLinkModel] directly from CBOR [bytes].
  factory MetadataLinkModel.fromCbor(Uint8List bytes) =>
      _$MetadataLinkModelFromCbor(bytes);

  /// Whether this link targets an episode entry rather than the anime entry itself.
  bool get isEpisodeLink => platformAnimeId != null;

  /// Public URL of the linked entry on the platform's website.
  ///
  /// Episode links resolve to the episode page when the platform exposes one
  /// (MyAnimeList, AniDB); otherwise they fall back to the parent anime page, which is
  /// what a manual review needs anyway. AniList exposes no episode entries.
  String? get url {
    if (isEpisodeLink) {
      final episodeUrl = _episodeUrl;
      if (episodeUrl != null) return episodeUrl;
    }

    final id = int.tryParse(platformAnimeId ?? platformId);
    if (id == null) return null;

    return switch (platform) {
      MetadataPlatform.ANILIST => 'https://anilist.co/anime/$id',
      MetadataPlatform.MYANIMELIST => 'https://myanimelist.net/anime/$id',
      MetadataPlatform.ANIDB => 'https://anidb.net/anime/$id',
      _ => null,
    };
  }

  /// Episode page URL of this link, or null when the platform or identifier shape
  /// does not allow one.
  String? get _episodeUrl {
    final animeId = platformAnimeId;
    if (animeId == null) return null;

    return switch (platform) {
      // platformId is "{animeId}/{episodeNumber}" on MyAnimeList.
      MetadataPlatform.MYANIMELIST => _malEpisodeUrl(animeId),
      // platformId is the AniDB episode `eid`.
      MetadataPlatform.ANIDB =>
        'https://anidb.net/perl-bin/animedb.pl'
            '?show=ep&aid=$animeId&eid=$platformId',
      _ => null,
    };
  }

  /// Builds a MyAnimeList episode URL for [animeId] from the composite
  /// `"{animeId}/{episodeNumber}"` identifier, or `null` when the episode
  /// number cannot be parsed.
  String? _malEpisodeUrl(String animeId) {
    final separator = platformId.indexOf('/');
    if (separator < 0) return null;

    final episodeNumber = int.tryParse(platformId.substring(separator + 1));
    if (episodeNumber == null) return null;

    return 'https://myanimelist.net/anime/$animeId/$episodeNumber';
  }
}
