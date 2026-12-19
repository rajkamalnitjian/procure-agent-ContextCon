package com.procureagent.crustdata;

import com.procureagent.audit.AuditService;
import com.procureagent.catalog.Product;
import com.procureagent.catalog.ProductRepository;
import com.procureagent.catalog.Supplier;
import com.procureagent.catalog.SupplierRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** When Crustdata fails, discovery records why and the purchase carries on with the catalog. */
class DiscoveryFallbackTest {

    @Test
    void crustdataFailureFallsBackToCatalog() {
        CrustdataClient client = mock(CrustdataClient.class);
        SupplierRepository suppliers = mock(SupplierRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        AuditService audit = mock(AuditService.class);

        Supplier vendor = new Supplier();
        vendor.id = 1L;
        Product p = new Product();
        p.supplierId = 1L;
        p.sku = "LAP-1";
        p.category = "LAPTOP";
        p.specs = "{\"ram_gb\": 16}";
        p.unitPricePaise = 50_000_00;
        when(client.available()).thenReturn(true);
        when(suppliers.findBySource("CATALOG")).thenReturn(List.of(vendor));
        when(products.findByCategory("LAPTOP")).thenReturn(List.of(p));
        when(client.post(eq("/company/search"), any(), anyString()))
                .thenThrow(new CrustdataClient.CrustdataException("Crustdata /company/search returned 503", null));

        int added = new SupplierDiscovery(client, suppliers, products, audit)
                .discover(7L, "LAPTOP", Map.of("ram_gb", 16));

        assertEquals(0, added);
        verify(audit).record(eq(7L), eq("SYSTEM"), eq("CRUSTDATA_UNAVAILABLE"),
                eq("Crustdata unavailable: using the internal supplier catalog"), anyString(), any());
        verify(suppliers, never()).save(any());
    }

    @Test
    void offWithoutKeyDoesNothing() {
        CrustdataClient client = mock(CrustdataClient.class);
        when(client.available()).thenReturn(false);
        AuditService audit = mock(AuditService.class);
        int added = new SupplierDiscovery(client, mock(SupplierRepository.class), mock(ProductRepository.class), audit)
                .discover(7L, "LAPTOP", Map.of());
        assertEquals(0, added);
        verify(audit, never()).record(any(), any(), any(), any(), any(), any());
    }
}
