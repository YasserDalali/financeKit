package com.finrisk.marketdata.sources;

import com.finrisk.marketdata.SignalsData.InsiderTrade;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Parses an SEC Form 4 ownership document into non-derivative insider trades. */
final class Form4 {
    private Form4() {}

    static List<InsiderTrade> parse(String xml) {
        List<InsiderTrade> out = new ArrayList<>();
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); // no external entities
            Document d = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            String owner = text(d.getDocumentElement(), "rptOwnerName");
            Element rel = first(d.getDocumentElement(), "reportingOwnerRelationship");
            String role = rel == null ? null : "1".equals(text(rel, "isDirector")) || "true".equals(text(rel, "isDirector")) ? "Director"
                    : text(rel, "officerTitle") != null ? text(rel, "officerTitle") : "1".equals(text(rel, "isTenPercentOwner")) ? "10% owner" : null;
            NodeList txs = d.getElementsByTagName("nonDerivativeTransaction");
            for (int i = 0; i < txs.getLength(); i++) {
                Element t = (Element) txs.item(i);
                String date = value(t, "transactionDate"), code = text(t, "transactionCode"), shares = value(t, "transactionShares");
                if (date == null || code == null || shares == null) continue;
                out.add(new InsiderTrade(owner == null ? "Unknown" : owner, LocalDate.parse(date.substring(0, 10)), code, Double.parseDouble(shares),
                        "A".equals(value(t, "transactionAcquiredDisposedCode")), num(value(t, "transactionPricePerShare")),
                        num(value(t, "sharesOwnedFollowingTransaction")), role));
            }
        } catch (Exception e) {
            // a malformed filing is skipped; the others still count
        }
        return out;
    }

    private static Element first(Element e, String tag) {
        NodeList n = e.getElementsByTagName(tag);
        return n.getLength() == 0 ? null : (Element) n.item(0);
    }

    private static String text(Element e, String tag) {
        Element x = first(e, tag);
        return x == null || x.getTextContent().isBlank() ? null : x.getTextContent().trim();
    }

    /** Form 4 wraps most numbers as <tag><value>..</value></tag>. */
    private static String value(Element e, String tag) {
        Element x = first(e, tag);
        if (x == null) return null;
        Element v = first(x, "value");
        String s = (v != null ? v : x).getTextContent().trim();
        return s.isEmpty() ? null : s;
    }

    private static Double num(String s) {
        try { return s == null ? null : Double.parseDouble(s); } catch (NumberFormatException e) { return null; }
    }
}
