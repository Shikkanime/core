// ignore_for_file: constant_identifier_names
// The constant names are the Kotlin wire values: they must stay UPPER_SNAKE to match the API.
/// Canonical age rating threshold, mirroring `fr.shikkanime.models.AgeRating`.
///
/// The declaration order mirrors the Kotlin enum so generated Protobuf ordinals stay aligned.
/// [unknown] is a client-side fallback for newer server values and excluded from Protobuf.
enum AgeRating {
  ALL,
  AGE_10,
  AGE_12,
  AGE_16,
  AGE_18,
  unknown,
}
