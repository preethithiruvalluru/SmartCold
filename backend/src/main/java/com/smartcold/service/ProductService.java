package com.smartcold.service;

import java.util.Comparator;
import java.util.List;

import com.smartcold.dto.ProductDtos.ProductRequest;
import com.smartcold.dto.ProductDtos.ProductResponse;
import com.smartcold.entity.Product;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Products and their storage limits. */
@Service
@RequiredArgsConstructor
@Transactional
public class ProductService {

    private final ProductRepository products;

    @Transactional(readOnly = true)
    public List<ProductResponse> list() {
        return products.findAll().stream().sorted(Comparator.comparing(Product::getId))
                .map(ProductResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return ProductResponse.from(find(id));
    }

    public ProductResponse create(ProductRequest request) {
        if (products.existsByNameIgnoreCase(request.name().trim())) {
            throw ApiException.conflict("A product with this name already exists");
        }
        Product product = new Product();
        apply(product, request);
        return ProductResponse.from(products.save(product));
    }

    public ProductResponse update(Long id, ProductRequest request) {
        Product product = find(id);
        apply(product, request);
        return ProductResponse.from(product);
    }

    /** Products are switched off, not deleted, because old shipments still refer to them. */
    public void deactivate(Long id) {
        find(id).setActive(false);
    }

    private void apply(Product product, ProductRequest r) {
        LimitRules.checkRange(r.minTempC(), r.targetTempC(), r.maxTempC(), r.warningMarginC());
        LimitRules.checkHumidity(r.minHumidityPct(), r.maxHumidityPct());
        product.setName(r.name().trim());
        product.setCategory(r.category());
        product.setMinTempC(r.minTempC());
        product.setMaxTempC(r.maxTempC());
        product.setTargetTempC(r.targetTempC());
        product.setWarningMarginC(r.warningMarginC());
        product.setMinHumidityPct(r.minHumidityPct());
        product.setMaxHumidityPct(r.maxHumidityPct());
        product.setLimitSource(r.limitSource().trim());
        product.setActive(r.active() == null || r.active());
    }

    private Product find(Long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
    }
}
