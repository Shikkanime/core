import 'dart:ui' show PlatformDispatcher;

import 'package:material_ui/material_ui.dart';

/// Signature for picking a date and time anchored to [initialDateTime].
///
/// Abstracted as a callback so dialogs can inject a deterministic picker in widget tests while
/// defaulting to [pickPlatformDateTime] in production.
typedef DateTimePickerCallback = Future<DateTime?> Function(
  BuildContext context, {
  required DateTime initialDateTime,
});

/// Opens the platform date and time pickers anchored at [initialDateTime] and returns the choice.
///
/// The dialogs resolve their labels and calendar conventions against the platform locale through
/// [Localizations.override] while the administration interface stays English. Returns `null` if
/// either dialog is dismissed or [context] unmounts before the second picker opens.
Future<DateTime?> pickPlatformDateTime(
  BuildContext context, {
  required DateTime initialDateTime,
}) async {
  final locale = PlatformDispatcher.instance.locale;

  final date = await showDialog<DateTime>(
    context: context,
    builder: (context) => Localizations.override(
      context: context,
      locale: locale,
      child: DatePickerDialog(
        initialDate: initialDateTime,
        firstDate: DateTime(1900),
        lastDate: DateTime(2100),
      ),
    ),
  );

  if (date == null || !context.mounted) return null;

  final time = await showDialog<TimeOfDay>(
    context: context,
    builder: (context) => Localizations.override(
      context: context,
      locale: locale,
      child: TimePickerDialog(
        initialTime: TimeOfDay.fromDateTime(initialDateTime),
      ),
    ),
  );

  if (time == null) return null;

  return DateTime(date.year, date.month, date.day, time.hour, time.minute);
}
