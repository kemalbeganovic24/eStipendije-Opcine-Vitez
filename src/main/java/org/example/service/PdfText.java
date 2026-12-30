package org.example.service;

import org.apache.pdfbox.pdmodel.font.PDFont;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class PdfText {
    private PdfText() {}

    /** Prelama po razmacima, a pojedinačnu riječ širu od retka dijeli po znakovima. */
    static List<String> wrap(String text, PDFont font, float size, float width) throws IOException {
        var lines = new ArrayList<String>();
        var line = new StringBuilder();
        float available = width * 1000 / size;
        float used = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            String glyph = Character.isWhitespace(cp) ? " " : Character.toString(cp);
            float advance = font.getStringWidth(glyph);
            if (used + advance > available && !line.isEmpty()) {
                int space = glyph.equals(" ") ? -1 : line.lastIndexOf(" ");
                int cut = space > 0 ? space : line.length();
                lines.add(line.substring(0, cut).stripTrailing());
                line.delete(0, space > 0 ? cut + 1 : cut);
                used = font.getStringWidth(line.toString());
            }
            if (line.isEmpty() && glyph.equals(" ")) continue;
            line.append(glyph);
            used += advance;
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }
}
