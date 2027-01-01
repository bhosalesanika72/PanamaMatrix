package com.panamamatrix.api;

import com.panamamatrix.model.PricingInput;
import com.panamamatrix.model.PricingResult;
import com.panamamatrix.pricing.OptionType;
import com.panamamatrix.service.PricingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/pricing")
@CrossOrigin(origins = "${panamamatrix.frontend-origin}")
public class PricingController {
    private final PricingService pricingService;

    public PricingController() {
        this(new PricingService());
    }

    PricingController(PricingService pricingService) {
        this.pricingService = pricingService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "nativeAvailable", pricingService.isNativeAvailable(),
                "backend", pricingService.getBackendDescription()
        );
    }

    @PostMapping("/black-scholes")
    public PricingResult priceBlackScholes(@RequestBody PricingRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("A pricing request body is required.");
        }
        PricingInput input = request.toPricingInput();
        OptionType optionType = request.toOptionType();
        return pricingService.priceBlackScholes(input, optionType);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRequest(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }

    @ExceptionHandler(ArithmeticException.class)
    public ResponseEntity<Map<String, String>> handleArithmeticError(ArithmeticException error) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("message", error.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableRequest() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", "Request body must be valid JSON containing pricing inputs."));
    }

    public record PricingRequest(
            Double underlyingPrice,
            Double strikePrice,
            Double volatility,
            Double riskFreeRate,
            Double timeToExpiryYears,
            String optionType
    ) {
        PricingInput toPricingInput() {
            requireField(underlyingPrice, "underlyingPrice");
            requireField(strikePrice, "strikePrice");
            requireField(volatility, "volatility");
            requireField(riskFreeRate, "riskFreeRate");
            requireField(timeToExpiryYears, "timeToExpiryYears");
            return new PricingInput(
                    underlyingPrice, strikePrice, volatility, riskFreeRate, timeToExpiryYears);
        }

        OptionType toOptionType() {
            if (optionType == null || optionType.isBlank()) {
                throw new IllegalArgumentException("optionType is required and must be CALL or PUT.");
            }
            try {
                return OptionType.valueOf(optionType.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("optionType must be CALL or PUT.");
            }
        }

        private static void requireField(Double value, String name) {
            if (value == null) {
                throw new IllegalArgumentException(name + " is required.");
            }
        }
    }
}
