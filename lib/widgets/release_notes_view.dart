import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import '../services/app_url_launcher.dart';

/// Parsed inline token kinds for [ReleaseNotesView] and unit tests.
enum ReleaseNoteSpanKind { text, bold, italic, code, link }

class ReleaseNoteInlineSpan {
  final ReleaseNoteSpanKind kind;
  final String text;
  final String? url;

  const ReleaseNoteInlineSpan(this.kind, this.text, {this.url});
}

/// Zero-dependency GitHub Release Markdown renderer inspired by LastWave's `ReleaseNotesText`.
/// Supports `#`–`####` headings, nested bullets, `---` dividers, `> [!IMPORTANT]`/`> [!NOTE]`
/// callout blocks, `**bold**`, `*italic*`, `` `code` ``, and clickable `[label](url)` links.
class ReleaseNotesView extends StatelessWidget {
  final String markdown;
  final Color textColor;
  final Color subTextColor;
  final Color accentColor;
  final bool isDark;

  const ReleaseNotesView({
    super.key,
    required this.markdown,
    required this.textColor,
    required this.subTextColor,
    required this.accentColor,
    required this.isDark,
  });

  static final RegExp _bulletRegex = RegExp(r'^[-*+]\s+');
  static final RegExp _ruleRegex = RegExp(r'^([-*_])\1{2,}$');
  static final RegExp _alertHeaderRegex = RegExp(r'^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]\s*$', caseSensitive: false);
  static final RegExp _inlineRegex = RegExp(
    r'!\[[^\]]*\]\([^)]*\)|\*\*(.+?)\*\*|__(.+?)__|`([^`]+)`|\*([^*]+?)\*|\[([^\]]+)\]\(([^)\s]+)\)',
  );

  /// Parses inline markdown constructs while gracefully falling back to plain text on unknowns.
  static List<ReleaseNoteInlineSpan> parseInlineSpans(String input) {
    final spans = <ReleaseNoteInlineSpan>[];
    var cursor = 0;

    for (final match in _inlineRegex.allMatches(input)) {
      if (match.start > cursor) {
        spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.text, input.substring(cursor, match.start)));
      }
      final full = match.group(0) ?? '';
      final boldA = match.group(1);
      final boldB = match.group(2);
      final code = match.group(3);
      final italic = match.group(4);
      final linkLabel = match.group(5);
      final linkUrl = match.group(6);

      if (full.startsWith('!')) {
        // Drop embedded markdown images cleanly
      } else if ((boldA != null && boldA.isNotEmpty) || (boldB != null && boldB.isNotEmpty)) {
        spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.bold, boldA ?? boldB!));
      } else if (code != null && code.isNotEmpty) {
        spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.code, code));
      } else if (italic != null && italic.isNotEmpty) {
        spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.italic, italic));
      } else if (linkLabel != null && linkUrl != null) {
        spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.link, linkLabel, url: linkUrl));
      } else if (full.isNotEmpty) {
        spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.text, full));
      }
      cursor = match.end;
    }

    if (cursor < input.length) {
      spans.add(ReleaseNoteInlineSpan(ReleaseNoteSpanKind.text, input.substring(cursor)));
    }
    return spans;
  }

  static List<String> normalizeLines(String markdown) {
    final rawLines = markdown.replaceAll('\r\n', '\n').split('\n');
    int start = 0;
    while (start < rawLines.length && rawLines[start].trim().isEmpty) {
      start++;
    }
    int end = rawLines.length;
    while (end > start && rawLines[end - 1].trim().isEmpty) {
      end--;
    }
    return rawLines.sublist(start, end);
  }

  @override
  Widget build(BuildContext context) {
    final lines = normalizeLines(markdown.trim().isEmpty ? 'No release notes provided.' : markdown);
    final widgets = <Widget>[];

    int i = 0;
    bool previousBlank = false;
    while (i < lines.length) {
      final raw = lines[i].trimRight();
      final trimmed = raw.trimLeft();

      if (trimmed.isEmpty) {
        if (!previousBlank && widgets.isNotEmpty) {
          widgets.add(const SizedBox(height: 6));
        }
        previousBlank = true;
        i++;
        continue;
      }
      previousBlank = false;

      if (trimmed.startsWith('>')) {
        final quoteLines = <String>[];
        while (i < lines.length && lines[i].trimLeft().startsWith('>')) {
          var q = lines[i].trimLeft().substring(1);
          if (q.startsWith(' ')) q = q.substring(1);
          quoteLines.add(q);
          i++;
        }
        widgets.add(_buildCallout(context, quoteLines));
        continue;
      }

      if (_ruleRegex.hasMatch(trimmed)) {
        widgets.add(
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Divider(
              height: 1,
              thickness: 0.7,
              color: isDark ? const Color(0x22FFFFFF) : const Color(0x18000000),
            ),
          ),
        );
        i++;
        continue;
      }

      if (trimmed.startsWith('#')) {
        int level = 0;
        while (level < trimmed.length && trimmed[level] == '#') {
          level++;
        }
        final headingText = trimmed.substring(level).trim();
        if (headingText.isNotEmpty) {
          final fontSize = level <= 2 ? 15.5 : (level == 3 ? 14.0 : 13.0);
          widgets.add(
            Padding(
              padding: EdgeInsets.only(top: widgets.isEmpty ? 0 : 8, bottom: 3),
              child: _buildRichLine(
                context,
                headingText,
                baseStyle: TextStyle(
                  fontSize: fontSize,
                  fontWeight: FontWeight.w700,
                  height: 1.35,
                  color: textColor,
                ),
              ),
            ),
          );
        }
        i++;
        continue;
      }

      final bulletMatch = _bulletRegex.firstMatch(trimmed);
      if (bulletMatch != null) {
        final indentSpaces = raw.length - trimmed.length;
        final depth = (indentSpaces ~/ 2).clamp(0, 3);
        final content = trimmed.substring(bulletMatch.end).trim();
        widgets.add(
          Padding(
            padding: EdgeInsets.only(left: 4.0 + depth * 14.0, top: 2, bottom: 2),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '•',
                  style: TextStyle(
                    fontSize: 13.5,
                    height: 1.45,
                    fontWeight: FontWeight.w700,
                    color: accentColor,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _buildRichLine(
                    context,
                    content,
                    baseStyle: TextStyle(
                      fontSize: 12.8,
                      height: 1.45,
                      color: textColor.withValues(alpha: 0.9),
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
        i++;
        continue;
      }

      widgets.add(
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 2),
          child: _buildRichLine(
            context,
            trimmed,
            baseStyle: TextStyle(
              fontSize: 13.0,
              height: 1.45,
              color: textColor.withValues(alpha: 0.9),
            ),
          ),
        ),
      );
      i++;
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: widgets,
    );
  }

  Widget _buildCallout(BuildContext context, List<String> quoteLines) {
    String? alertKind;
    final bodyLines = <String>[];
    for (var idx = 0; idx < quoteLines.length; idx++) {
      final line = quoteLines[idx].trim();
      if (idx == 0) {
        final match = _alertHeaderRegex.firstMatch(line);
        if (match != null) {
          alertKind = match.group(1)?.toUpperCase();
          continue;
        }
      }
      if (line.isNotEmpty) bodyLines.add(line);
    }

    final Color calloutColor = switch (alertKind) {
      'WARNING' || 'CAUTION' => const Color(0xFFF59E0B),
      'TIP' => const Color(0xFF10B981),
      _ => accentColor,
    };

    return Container(
      width: double.infinity,
      margin: const EdgeInsets.symmetric(vertical: 6),
      padding: const EdgeInsets.fromLTRB(12, 10, 12, 10),
      decoration: BoxDecoration(
        color: calloutColor.withValues(alpha: isDark ? 0.12 : 0.08),
        borderRadius: BorderRadius.circular(12),
        border: Border(
          left: BorderSide(color: calloutColor, width: 3),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (alertKind != null) ...[
            Text(
              alertKind,
              style: TextStyle(
                fontFamily: 'JetBrainsMono',
                fontSize: 10.5,
                fontWeight: FontWeight.w700,
                letterSpacing: 0.7,
                color: calloutColor,
              ),
            ),
            const SizedBox(height: 4),
          ],
          for (final body in bodyLines)
            Padding(
              padding: const EdgeInsets.only(top: 1, bottom: 1),
              child: _buildRichLine(
                context,
                body,
                baseStyle: TextStyle(
                  fontSize: 12.5,
                  height: 1.4,
                  color: textColor.withValues(alpha: 0.92),
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _buildRichLine(
    BuildContext context,
    String line, {
    required TextStyle baseStyle,
  }) {
    final parsed = parseInlineSpans(line);
    return Text.rich(
      TextSpan(
        style: baseStyle,
        children: [
          for (final span in parsed) _toInlineSpan(context, span, baseStyle),
        ],
      ),
    );
  }

  InlineSpan _toInlineSpan(
    BuildContext context,
    ReleaseNoteInlineSpan span,
    TextStyle baseStyle,
  ) {
    switch (span.kind) {
      case ReleaseNoteSpanKind.text:
        return TextSpan(text: span.text);
      case ReleaseNoteSpanKind.bold:
        return TextSpan(
          text: span.text,
          style: baseStyle.copyWith(fontWeight: FontWeight.w700, color: textColor),
        );
      case ReleaseNoteSpanKind.italic:
        return TextSpan(
          text: span.text,
          style: baseStyle.copyWith(fontStyle: FontStyle.italic, color: subTextColor),
        );
      case ReleaseNoteSpanKind.code:
        return TextSpan(
          text: ' ${span.text} ',
          style: TextStyle(
            fontFamily: 'JetBrainsMono',
            fontSize: (baseStyle.fontSize ?? 13) - 1.2,
            color: accentColor,
            backgroundColor: accentColor.withValues(alpha: isDark ? 0.14 : 0.10),
          ),
        );
      case ReleaseNoteSpanKind.link:
        final url = span.url;
        return TextSpan(
          text: span.text,
          style: baseStyle.copyWith(
            color: accentColor,
            fontWeight: FontWeight.w600,
            decoration: TextDecoration.underline,
            decorationColor: accentColor,
          ),
          recognizer: url == null
              ? null
              : (TapGestureRecognizer()..onTap = () => AppUrlLauncher.openUrl(context, url)),
        );
    }
  }
}
