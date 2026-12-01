import 'dart:ui' show PlatformDispatcher;

import 'package:intl/intl.dart';

/// Locale the dates are formatted and parsed in: the platform one, so a French
/// system reads `04/04/2007 21:00` and an English one `4/4/2007 9:00 PM`.
String platformLocale() => PlatformDispatcher.instance.locale.toString();

/// Formats a date and time in the platform locale.
String formatDateTime(DateTime value, [String? locale]) =>
    DateFormat.yMd(locale ?? platformLocale()).add_jm().format(value);

/// Parses a date and time written in the platform locale.
///
/// Returns `null` when the text does not fit the locale pattern: the caller reverts the
/// field instead of sending a guessed date.
DateTime? parseDateTime(String text, [String? locale]) {
  try {
    return DateFormat.yMd(locale ?? platformLocale())
        .add_jm()
        .parse(text.trim());
  } on FormatException {
    return null;
  }
}

/// Formats an optional audit date, with a dash when the API did not publish one.
String formatOptionalDateTime(DateTime? value) =>
    value == null ? '—' : formatDateTime(value);

/// Formats a duration in seconds as whole minutes.
int durationInMinutes(int seconds) => (seconds / 60).round();
