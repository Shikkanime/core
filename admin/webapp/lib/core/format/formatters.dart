import 'dart:ui' show PlatformDispatcher;

import 'package:intl/intl.dart';

/// Locale the dates are formatted and parsed in: the platform one, so a French
/// system reads `04/04/2007 21:00` and an English one `4/4/2007 9:00 PM`.
String platformLocale() => PlatformDispatcher.instance.locale.toString();

/// Formats [value] as a date and time in [locale], defaulting to [platformLocale].
String formatDateTime(DateTime value, [String? locale]) =>
    DateFormat.yMd(locale ?? platformLocale()).add_jm().format(value);

/// Formats an optional audit timestamp [value], returning a dash when `null`.
String formatOptionalDateTime(DateTime? value) =>
    value == null ? '—' : formatDateTime(value);

/// Rounds a duration in [seconds] to whole minutes.
int durationInMinutes(int seconds) => (seconds / 60).round();
