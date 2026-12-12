using System.Text;
using System.Text.RegularExpressions;
using Microsoft.UI;
using Microsoft.UI.Text;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Documents;
using Microsoft.UI.Xaml.Media;
using OpenCode.Windows.Theme;
using Windows.ApplicationModel.DataTransfer;
using Windows.System;
using Windows.UI;

namespace OpenCode.Windows.Controls;

/// <summary>
/// AOT-safe native WinUI 3 Markdown renderer.
/// Renders headings, paragraphs, bold/italic, inline code (JetBrains Mono), clickable links,
/// bullet &amp; numbered lists, blockquotes, horizontal rules, and fenced code blocks with Copy button.
/// </summary>
public static partial class MarkdownRenderer
{
    [GeneratedRegex(@"(\[([^\]]+)\]\((https?://[^\s\)]+)\)|`([^`]+)`|\*\*\*([^*]+)\*\*\*|\*\*([^*]+)\*\*|\*([^*\n]+)\*|(https?://[^\s\)\]]+))", RegexOptions.Compiled)]
    private static partial Regex InlineTokenRegex();

    [GeneratedRegex(@"^\s*(\d+)\.\s+(.*)$", RegexOptions.Compiled)]
    private static partial Regex OrderedListRegex();

    public static UIElement Render(string markdown, AppThemePalette theme)
    {
        var root = new StackPanel { Spacing = 8 };
        if (string.IsNullOrWhiteSpace(markdown)) return root;

        string[] lines = markdown.Replace("\r\n", "\n").Split('\n');
        var paragraphBuffer = new List<string>();

        void FlushParagraph()
        {
            if (paragraphBuffer.Count == 0) return;
            string joined = string.Join("\n", paragraphBuffer);
            paragraphBuffer.Clear();
            root.Children.Add(BuildRichText(joined, theme, fontSize: 14, lineHeight: 22));
        }

        int i = 0;
        while (i < lines.Length)
        {
            string line = lines[i];
            string trimmed = line.TrimStart();

            // Fenced code block ```lang
            if (trimmed.StartsWith("```", StringComparison.Ordinal))
            {
                FlushParagraph();
                string lang = trimmed[3..].Trim();
                var codeSb = new StringBuilder();
                i++;
                while (i < lines.Length && !lines[i].TrimStart().StartsWith("```", StringComparison.Ordinal))
                {
                    if (codeSb.Length > 0) codeSb.Append('\n');
                    codeSb.Append(lines[i]);
                    i++;
                }
                if (i < lines.Length) i++; // consume closing ```
                root.Children.Add(BuildCodeBlock(codeSb.ToString(), lang, theme));
                continue;
            }

            // Blank line -> paragraph break
            if (string.IsNullOrWhiteSpace(line))
            {
                FlushParagraph();
                i++;
                continue;
            }

            // Horizontal rule
            if (trimmed is "---" or "***" or "___")
            {
                FlushParagraph();
                root.Children.Add(new Border
                {
                    Height = 1,
                    Background = new SolidColorBrush(theme.Border),
                    Margin = new Thickness(0, 4, 0, 4),
                });
                i++;
                continue;
            }

            // Headings (#, ##, ###)
            if (trimmed.StartsWith("### ", StringComparison.Ordinal))
            {
                FlushParagraph();
                root.Children.Add(BuildHeading(trimmed[4..].Trim(), 15.5, theme));
                i++;
                continue;
            }
            if (trimmed.StartsWith("## ", StringComparison.Ordinal))
            {
                FlushParagraph();
                root.Children.Add(BuildHeading(trimmed[3..].Trim(), 17.5, theme));
                i++;
                continue;
            }
            if (trimmed.StartsWith("# ", StringComparison.Ordinal))
            {
                FlushParagraph();
                root.Children.Add(BuildHeading(trimmed[2..].Trim(), 20, theme));
                i++;
                continue;
            }

            // Blockquote (> ...)
            if (trimmed.StartsWith("> ", StringComparison.Ordinal))
            {
                FlushParagraph();
                var quoteLines = new List<string>();
                while (i < lines.Length && lines[i].TrimStart().StartsWith("> ", StringComparison.Ordinal))
                {
                    quoteLines.Add(lines[i].TrimStart()[2..]);
                    i++;
                }
                root.Children.Add(new Border
                {
                    BorderBrush = new SolidColorBrush(theme.Accent),
                    BorderThickness = new Thickness(3, 0, 0, 0),
                    Background = new SolidColorBrush(Color.FromArgb(40, theme.Card.R, theme.Card.G, theme.Card.B)),
                    Padding = new Thickness(12, 6, 10, 6),
                    CornerRadius = new CornerRadius(0, 6, 6, 0),
                    Child = BuildRichText(string.Join("\n", quoteLines), theme, fontSize: 13.5, lineHeight: 20, muted: true),
                });
                continue;
            }

            // Bullet list (- or *)
            if (trimmed.StartsWith("- ", StringComparison.Ordinal) || trimmed.StartsWith("* ", StringComparison.Ordinal))
            {
                FlushParagraph();
                var row = new Grid { ColumnSpacing = 8, Margin = new Thickness(6, 0, 0, 0) };
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });

                var dot = new TextBlock
                {
                    Text = "•",
                    FontSize = 14,
                    FontFamily = AppThemePalette.UiFont,
                    Foreground = new SolidColorBrush(theme.Accent),
                    VerticalAlignment = VerticalAlignment.Top,
                };
                var content = BuildRichText(trimmed[2..], theme, fontSize: 14, lineHeight: 21);
                Grid.SetColumn(dot, 0);
                Grid.SetColumn(content, 1);
                row.Children.Add(dot);
                row.Children.Add(content);
                root.Children.Add(row);
                i++;
                continue;
            }

            // Numbered list (1. ...)
            var numMatch = OrderedListRegex().Match(line);
            if (numMatch.Success)
            {
                FlushParagraph();
                var row = new Grid { ColumnSpacing = 8, Margin = new Thickness(6, 0, 0, 0) };
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });

                var num = new TextBlock
                {
                    Text = numMatch.Groups[1].Value + ".",
                    FontSize = 13.5,
                    FontWeight = FontWeights.SemiBold,
                    FontFamily = AppThemePalette.UiFont,
                    Foreground = new SolidColorBrush(theme.Accent),
                    VerticalAlignment = VerticalAlignment.Top,
                };
                var content = BuildRichText(numMatch.Groups[2].Value, theme, fontSize: 14, lineHeight: 21);
                Grid.SetColumn(num, 0);
                Grid.SetColumn(content, 1);
                row.Children.Add(num);
                row.Children.Add(content);
                root.Children.Add(row);
                i++;
                continue;
            }

            paragraphBuffer.Add(line);
            i++;
        }

        FlushParagraph();
        return root;
    }

    private static UIElement BuildHeading(string text, double fontSize, AppThemePalette theme)
    {
        return new TextBlock
        {
            Text = text,
            FontFamily = AppThemePalette.UiFont,
            FontSize = fontSize,
            FontWeight = FontWeights.SemiBold,
            Foreground = new SolidColorBrush(theme.TextPrimary),
            TextWrapping = TextWrapping.Wrap,
            IsTextSelectionEnabled = true,
            Margin = new Thickness(0, 6, 0, 2),
        };
    }

    private static UIElement BuildCodeBlock(string code, string language, AppThemePalette theme)
    {
        var outer = new Border
        {
            Background = new SolidColorBrush(theme.CodeSurface),
            BorderBrush = new SolidColorBrush(theme.Border),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(10),
            Margin = new Thickness(0, 4, 0, 4),
        };

        var stack = new StackPanel();

        // Header bar with language badge + Copy button
        var header = new Grid
        {
            Background = new SolidColorBrush(theme.Card),
            Padding = new Thickness(12, 6, 8, 6),
        };
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        header.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

        header.Children.Add(new TextBlock
        {
            Text = string.IsNullOrWhiteSpace(language) ? "code" : language.ToLowerInvariant(),
            FontFamily = AppThemePalette.MonoFont,
            FontSize = 11.5,
            Foreground = new SolidColorBrush(theme.TextSecondary),
            VerticalAlignment = VerticalAlignment.Center,
        });

        var copyBtn = new Button
        {
            Content = "Copy",
            FontFamily = AppThemePalette.UiFont,
            FontSize = 11,
            CornerRadius = new CornerRadius(6),
            Padding = new Thickness(8, 3, 8, 3),
            BorderThickness = new Thickness(1),
        };
        AppThemePalette.ApplyButtonColors(
            copyBtn,
            Colors.Transparent,
            theme.CardHover,
            theme.Border,
            theme.TextSecondary,
            theme.TextPrimary,
            theme.Border,
            theme.Accent);

        string capturedCode = code;
        copyBtn.Click += (_, _) =>
        {
            var dp = new DataPackage();
            dp.SetText(capturedCode);
            Clipboard.SetContent(dp);
            copyBtn.Content = "Copied!";
        };
        Grid.SetColumn(copyBtn, 1);
        header.Children.Add(copyBtn);

        var codeScroll = new ScrollViewer
        {
            HorizontalScrollBarVisibility = ScrollBarVisibility.Auto,
            VerticalScrollBarVisibility = ScrollBarVisibility.Disabled,
            Padding = new Thickness(12, 10, 12, 10),
            Content = new TextBlock
            {
                Text = code,
                FontFamily = AppThemePalette.MonoFont,
                FontSize = 12.5,
                LineHeight = 19,
                Foreground = new SolidColorBrush(theme.TextPrimary),
                IsTextSelectionEnabled = true,
            },
        };

        stack.Children.Add(header);
        stack.Children.Add(codeScroll);
        outer.Child = stack;
        return outer;
    }

    private static RichTextBlock BuildRichText(
        string text,
        AppThemePalette theme,
        double fontSize,
        double lineHeight,
        bool muted = false)
    {
        var rtb = new RichTextBlock
        {
            FontFamily = AppThemePalette.UiFont,
            FontSize = fontSize,
            LineHeight = lineHeight,
            Foreground = new SolidColorBrush(muted ? theme.TextSecondary : theme.TextPrimary),
            TextWrapping = TextWrapping.Wrap,
            IsTextSelectionEnabled = true,
        };

        var para = new Paragraph();
        int lastIdx = 0;

        foreach (Match m in InlineTokenRegex().Matches(text))
        {
            if (m.Index > lastIdx)
            {
                para.Inlines.Add(new Run { Text = text[lastIdx..m.Index] });
            }

            if (m.Groups[2].Success && m.Groups[3].Success)
            {
                // [label](url)
                AddLinkInline(para, m.Groups[2].Value, m.Groups[3].Value, theme);
            }
            else if (m.Groups[4].Success)
            {
                // `inline code`
                para.Inlines.Add(new Run
                {
                    Text = " " + m.Groups[4].Value + " ",
                    FontFamily = AppThemePalette.MonoFont,
                    FontSize = fontSize - 1,
                    Foreground = new SolidColorBrush(theme.Accent),
                });
            }
            else if (m.Groups[5].Success)
            {
                // ***bold italic***
                var b = new Bold();
                var it = new Italic();
                it.Inlines.Add(new Run { Text = m.Groups[5].Value });
                b.Inlines.Add(it);
                para.Inlines.Add(b);
            }
            else if (m.Groups[6].Success)
            {
                // **bold**
                var b = new Bold();
                b.Inlines.Add(new Run { Text = m.Groups[6].Value });
                para.Inlines.Add(b);
            }
            else if (m.Groups[7].Success)
            {
                // *italic*
                var it = new Italic();
                it.Inlines.Add(new Run { Text = m.Groups[7].Value });
                para.Inlines.Add(it);
            }
            else if (m.Groups[8].Success)
            {
                // bare URL
                AddLinkInline(para, m.Groups[8].Value, m.Groups[8].Value, theme);
            }

            lastIdx = m.Index + m.Length;
        }

        if (lastIdx < text.Length)
        {
            para.Inlines.Add(new Run { Text = text[lastIdx..] });
        }

        rtb.Blocks.Add(para);
        return rtb;
    }

    private static void AddLinkInline(Paragraph para, string label, string url, AppThemePalette theme)
    {
        var link = new Hyperlink
        {
            Foreground = new SolidColorBrush(theme.Accent),
            UnderlineStyle = UnderlineStyle.Single,
        };
        link.Inlines.Add(new Run { Text = label });
        string capturedUrl = url;
        link.Click += async (_, _) =>
        {
            if (Uri.TryCreate(capturedUrl, UriKind.Absolute, out var uri))
            {
                try { await Launcher.LaunchUriAsync(uri); } catch { }
            }
        };
        para.Inlines.Add(link);
    }
}
