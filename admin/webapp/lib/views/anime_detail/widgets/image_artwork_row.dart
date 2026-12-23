import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/widgets/artwork_preview.dart';
import 'package:shikkanime_admin/core/widgets/image_type_icon.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';

/// One artwork row of the anime detail: its type and its URL as an always-editable field.
///
/// The URL is a field in place: Enter or a focus loss submits it to [onSubmit], Escape restores
/// the stored value. An unchanged or emptied value is never sent. A manual image also carries
/// a badge and a release action forwarded to [onReset]. Both callbacks return `null` on success
/// or the error message to display.
class ImageArtworkRow extends StatefulWidget {
  /// Creates an artwork row for [image] controlled by [enabled], [onSubmit], and [onReset], with an optional widget [key].
  const ImageArtworkRow({
    super.key,
    required this.image,
    required this.enabled,
    required this.onSubmit,
    required this.onReset,
  });

  /// Artwork image entry displayed and edited by this row.
  final ImageModel image;

  /// Whether the URL input and release action are interactive.
  final bool enabled;

  /// Callback submitting a new URL; returns `null` on success or an error message.
  final Future<String?> Function(String url) onSubmit;

  /// Callback releasing the manual override; returns `null` on success or an error message.
  final Future<String?> Function() onReset;

  @override
  State<ImageArtworkRow> createState() => _ImageArtworkRowState();
}

class _ImageArtworkRowState extends State<ImageArtworkRow> {
  late final TextEditingController _controller;
  late final FocusNode _focusNode;
  bool _saving = false;

  /// The artwork image entry supplied by the widget.
  ImageModel get image => widget.image;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(text: widget.image.url);
    _focusNode = FocusNode()..addListener(_onFocusChange);
  }

  @override
  void didUpdateWidget(ImageArtworkRow oldWidget) {
    super.didUpdateWidget(oldWidget);

    if (widget.image.url != oldWidget.image.url && !_focusNode.hasFocus) {
      _controller.text = widget.image.url;
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    _focusNode.dispose();
    super.dispose();
  }

  /// Submits the field when it loses focus, like Enter does.
  void _onFocusChange() {
    if (!_focusNode.hasFocus) _save();
  }

  /// Restores the stored URL and leaves the field.
  void _revert() {
    _controller.text = widget.image.url;
    _focusNode.unfocus();
  }

  /// Submits the trimmed URL when non-empty and changed, or reverts empty input.
  Future<void> _save() async {
    final url = _controller.text.trim();

    if (_saving || url.isEmpty) {
      if (url.isEmpty) _revert();
      return;
    }

    if (url == widget.image.url) return;

    setState(() => _saving = true);
    final error = await widget.onSubmit(url);

    if (!mounted) return;

    setState(() => _saving = false);

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(error ?? AppLocalizations.of(context)!.artworkUpdated),
      ),
    );
  }

  /// Releases the manual artwork override and reports the outcome in a snackbar.
  Future<void> _release() async {
    final localizations = AppLocalizations.of(context)!;
    final error = await widget.onReset();

    if (!mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(error ?? localizations.artworkReleased)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;

    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Row(
        children: [
          ArtworkPreview(image: image),
          const SizedBox(width: 10),
          if (image.manual) ...[
            Tooltip(
              message: localizations.manualArtwork,
              child: Icon(
                Icons.edit,
                size: 14,
                color: theme.colorScheme.primary,
              ),
            ),
            const SizedBox(width: 6),
          ],
          Tooltip(
            message: localizations.imageTypeName(image.type.name),
            child: Icon(
              imageTypeIcon(image.type),
              size: 14,
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(width: 4),
          Text(
            '${localizations.imageTypeName(image.type.name)} — ',
            style: theme.textTheme.bodySmall,
          ),
          Expanded(
            child: CallbackShortcuts(
              bindings: {
                const SingleActivator(LogicalKeyboardKey.escape): _revert,
              },
              child: TextField(
                controller: _controller,
                focusNode: _focusNode,
                enabled: widget.enabled && !_saving,
                keyboardType: TextInputType.url,
                style: theme.textTheme.bodySmall,
                decoration: InputDecoration(
                  isDense: true,
                  hintText: localizations.url,
                  border: const OutlineInputBorder(),
                  contentPadding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 6,
                  ),
                ),
                onSubmitted: (_) {
                  _save();
                  _focusNode.unfocus();
                },
              ),
            ),
          ),
          if (image.manual)
            IconButton(
              onPressed: widget.enabled ? _release : null,
              tooltip: localizations.releaseArtworkOverride,
              icon: const Icon(Icons.undo),
              visualDensity: VisualDensity.compact,
            ),
        ],
      ),
    );
  }
}
