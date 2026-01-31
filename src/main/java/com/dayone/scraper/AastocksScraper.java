package com.dayone.scraper;

import com.dayone.model.Company;
import com.dayone.model.Dividend;
import com.dayone.model.ScrapedResult;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class AastocksScraper implements Scraper {

    private static final String URL =
            "https://www.aastocks.com/en/usq/analysis/dividend.aspx?symbol=%s";

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    @Override
    public Company scrapCompanyByTicker(String ticker) {
        try {
            Document doc = getDocument(ticker);

            Element h1 = doc.select("h1").first();
            String name = (h1 != null) ? h1.text() : null;

            if (!StringUtils.hasText(name)) {
                Company c = new Company();
                c.setTicker(ticker.toUpperCase());
                c.setName(ticker.toUpperCase());
                return c;
            }

            name = name.replaceAll("\\(.*?\\)", "").trim();
            name = name.replaceAll("\\s+-\\s+Dividend\\s+History.*$", "").trim();

            if (!StringUtils.hasText(name)) {
                name = ticker.toUpperCase();
            }

            Company c = new Company();
            c.setTicker(ticker.toUpperCase());
            c.setName(name);
            return c;

        } catch (Exception e) {
            Company c = new Company();
            c.setTicker(ticker.toUpperCase());
            c.setName(ticker.toUpperCase());
            return c;
        }
    }


    @Override
    public ScrapedResult scrap(Company company) {
        ScrapedResult result = new ScrapedResult();
        result.setCompany(company);

        try {
            Document doc = getDocument(company.getTicker());
            Element table = findDividendTable(doc);
            if (table == null) {
                result.setDividends(new ArrayList<>());
                return result;
            }

            List<Dividend> dividends = parseDividends(table);
            result.setDividends(dividends);
            return result;

        } catch (Exception e) {
            result.setDividends(new ArrayList<>());
            return result;
        }
    }


    private Document getDocument(String ticker) throws IOException {
        String url = String.format(URL, ticker.toUpperCase());

        return Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36")
                .timeout(10_000)
                .get();
    }

    private Element findDividendTable(Document doc) {
        Elements tables = doc.select("table");
        for (Element table : tables) {
            String headerText = table.select("tr").first() != null ? table.select("tr").first().text() : "";

            if (headerText.contains("Ex-date") && headerText.contains("Amount")) {
                return table;
            }
        }

        Element marker = doc.select("*:containsOwn(Dividend pay history)").first();
        if (marker != null) {
            Element near = marker.parent();
            if (near != null) {
                Element t = near.select("table").first();
                if (t != null) return t;
            }
        }
        return null;
    }

    private List<Dividend> parseDividends(Element table) {
        List<Dividend> list = new ArrayList<>();
        Elements rows = table.select("tr");

        for (int i = 1; i < rows.size(); i++) {
            Element row = rows.get(i);
            Elements tds = row.select("td");
            if (tds.size() < 4) continue;

            String exDateStr = tds.get(0).text().trim();       // 2025/11/10
            String amountStr = tds.get(3).text().trim();       // USD 0.26  (혹은 0.26)
            if (!StringUtils.hasText(exDateStr) || !StringUtils.hasText(amountStr)) continue;

            LocalDate exDate = LocalDate.parse(exDateStr, DATE_FMT);
            String normalizedAmount = amountStr
                    .replace("USD", "")
                    .replace("$", "")
                    .trim();

            list.add(new Dividend(LocalDateTime.of(exDate, java.time.LocalTime.MIDNIGHT), normalizedAmount));
        }

        return list;
    }
}
