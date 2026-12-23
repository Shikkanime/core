import 'package:material_ui/material_ui.dart';

/// Title of a section inside a detail card.
class DetailSectionTitle extends StatelessWidget {
  /// Creates a section heading displaying [title] with an optional widget [key].
  const DetailSectionTitle({super.key, required this.title});

  /// Heading text displayed above the section content.
  final String title;

  @override
  Widget build(BuildContext context) =>
      Text(title, style: Theme.of(context).textTheme.titleSmall);
}

/// Label and value of one field of a detail card.
class DetailInfoRow extends StatelessWidget {
  /// Creates a detail row pairing [label] with [value], optional [trailing], and widget [key].
  const DetailInfoRow({
    super.key,
    required this.label,
    required this.value,
    this.trailing,
  });

  /// Field name displayed in the leading column.
  final String label;

  /// Selectable value displayed next to [label].
  final String value;

  /// Optional widget placed after the value, for example a link to a related screen.
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);

    return Padding(
      padding: const EdgeInsets.only(bottom: 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 140,
            child: Text(
              label,
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
          Expanded(
            child: SelectableText(value, style: theme.textTheme.bodySmall),
          ),
          if (trailing != null) ...[const SizedBox(width: 4), trailing!],
        ],
      ),
    );
  }
}

/// Compact badge carrying a locale code.
class LocaleBadge extends StatelessWidget {
  /// Creates a compact badge showing [locale] with an optional widget [key].
  const LocaleBadge({super.key, required this.locale});

  /// Locale code rendered inside the badge.
  final String locale;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 1),
      decoration: BoxDecoration(
        color: theme.colorScheme.surfaceContainerHighest,
        borderRadius: BorderRadius.circular(4),
      ),
      child: Text(locale, style: theme.textTheme.labelSmall),
    );
  }
}

/// Placeholder of a detail field the database leaves empty.
class EmptyDetailValue extends StatelessWidget {
  /// Creates a placeholder dash for an empty detail field with an optional widget [key].
  const EmptyDetailValue({super.key});

  @override
  Widget build(BuildContext context) => Text(
    '—',
    style: Theme.of(context).textTheme.bodySmall
        ?.copyWith(color: Theme.of(context).colorScheme.onSurfaceVariant),
  );
}
