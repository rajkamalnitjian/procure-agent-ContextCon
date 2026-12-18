package com.procureagent.catalog;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/suppliers")
    public List<Supplier> suppliers() {
        return catalog.suppliers();
    }

    @GetMapping("/products")
    public List<Product> products(@RequestParam(required = false) String category,
                                  @RequestParam(required = false) String query) {
        return catalog.search(category, query);
    }

    @GetMapping("/requests/{requestId}/quotes")
    public List<Quote> quotes(@PathVariable Long requestId) {
        return catalog.quotesFor(requestId);
    }
}
