// ignore_for_file: constant_identifier_names
// The constant names are the Kotlin wire values: they must stay UPPER_SNAKE to match the API.
/// Canonical anime genre, mirroring `fr.shikkanime.models.Genre`.
///
/// The declaration order mirrors the Kotlin enum so generated Protobuf ordinals stay aligned.
/// [unknown] is a client-side fallback for newer server values and excluded from Protobuf.
enum Genre {
  ACTION,
  ADVENTURE,
  COMEDY,
  DRAMA,
  ECCHI,
  FANTASY,
  HAREM,
  HISTORICAL,
  HORROR,
  ISEKAI,
  JOSEI,
  KIDS,
  MARTIAL_ARTS,
  MECHA,
  MILITARY,
  MUSIC,
  MYSTERY,
  PSYCHOLOGICAL,
  ROMANCE,
  SCHOOL,
  SCI_FI,
  SEINEN,
  SHOJO,
  SHONEN,
  SLICE_OF_LIFE,
  SPORTS,
  SUPERNATURAL,
  THRILLER,
  unknown,
}
