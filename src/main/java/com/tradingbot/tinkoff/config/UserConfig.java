package com.tradingbot.tinkoff.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserConfig {
    // API Configuration
    private String apiToken;
    private boolean sandboxMode;

    // Trading Instruments
    private List<String> selectedInstruments;  // FIGIs

    // Strategy Configuration
    private Map<String, Object> strategyParameters;

    // Risk Management Settings
    private BigDecimal riskPercentage;
    private BigDecimal minPositionSize;
    private BigDecimal maxPositionPercent;

    /**
     * Creates a default UserConfig with conservative settings
     */
    public static UserConfig getDefaultConfig() {
        return UserConfig.builder()
                .apiToken("")
                .sandboxMode(true)
                .selectedInstruments(new ArrayList<>())
                .strategyParameters(new HashMap<>())
                .riskPercentage(new BigDecimal("1.0"))  // 1% risk per trade
                .minPositionSize(new BigDecimal("100.0"))  // Minimum 100 RUB
                .maxPositionPercent(new BigDecimal("10.0"))  // Maximum 10% of portfolio
                .build();
    }
}
