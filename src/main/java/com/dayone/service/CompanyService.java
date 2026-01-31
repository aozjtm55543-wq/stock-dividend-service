package com.dayone.service;

import com.dayone.exception.impl.AlreadyExistCompanyException;
import com.dayone.exception.impl.NoTickerException;
import com.dayone.model.Company;
import com.dayone.model.ScrapedResult;
import com.dayone.persist.CompanyRepository;
import com.dayone.persist.DividendRepository;
import com.dayone.persist.entity.CompanyEntity;
import com.dayone.persist.entity.DividendEntity;
import com.dayone.scraper.Scraper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.Trie;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;

import java.util.List;
import java.util.stream.Collectors;

import static com.dayone.model.constants.CacheKey.KEY_FINANCE;

@Slf4j
@Service
@AllArgsConstructor
public class CompanyService {

    private final Trie<String, String> trie;

    private final CompanyRepository companyRepository;
    private final DividendRepository dividendRepository;

    private final Scraper yahooFinanceScraper;

    public Company save(String ticker) {
        if (this.companyRepository.existsByTicker(ticker)) {
            throw new AlreadyExistCompanyException();
        }
        return this.storeCompanyAndDividend(ticker);
    }

    public Page<CompanyEntity> getAllCompany(Pageable pageable) {
        return this.companyRepository.findAll(pageable);
    }

    private Company storeCompanyAndDividend(String ticker) {
        Company company = this.yahooFinanceScraper.scrapCompanyByTicker(ticker);
        if (company == null || ObjectUtils.isEmpty(company.getName())) {
            throw new NoTickerException();
        }

        CompanyEntity companyEntity = this.companyRepository.save(new CompanyEntity(company));

        ScrapedResult scrapedResult = this.yahooFinanceScraper.scrap(company);
        List<DividendEntity> dividendEntities = scrapedResult.getDividends().stream()
                .map(d -> new DividendEntity(companyEntity.getId(), d))
                .collect(Collectors.toList());

        this.dividendRepository.saveAll(dividendEntities);

        return company;
    }

    public List<String> getCompanyNamesByKeyword(String keyword) {
        if (!org.springframework.util.StringUtils.hasText(keyword)) {
            return List.of();
        }
        // trie 기반 prefix 검색 + 최대 10개
        return this.autocomplete(keyword).stream()
                .limit(10)
                .collect(Collectors.toList());
    }

    public void addAutocompleteKeyword(String keyword) {
        if (org.springframework.util.StringUtils.hasText(keyword)) {
            this.trie.put(keyword, null);
        }
    }

    public List<String> autocomplete(String keyword) {
        return this.trie.prefixMap(keyword).keySet()
                .stream()
                .limit(10)
                .collect(Collectors.toList());
    }

    public void deleteAutocompleteKeyword(String keyword) {
        if (org.springframework.util.StringUtils.hasText(keyword)) {
            this.trie.remove(keyword);
        }
    }

    @CacheEvict(value = KEY_FINANCE, allEntries = true)
    public String deleteCompany(String ticker) {
        var companyEntity = this.companyRepository.findByTicker(ticker)
                .orElseThrow(NoTickerException::new);

        // 1) 배당금 삭제
        this.dividendRepository.deleteAllByCompanyId(companyEntity.getId());

        // 2) 회사 삭제
        this.companyRepository.delete(companyEntity);

        // 3) 자동완성 키워드 삭제
        this.deleteAutocompleteKeyword(companyEntity.getName());

        return companyEntity.getName();
    }
}
