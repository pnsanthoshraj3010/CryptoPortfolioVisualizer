package com.cryptoviz.portfolio.controller;

import com.cryptoviz.portfolio.dto.response.ChartPointDto;
import com.cryptoviz.portfolio.dto.response.CoinQuoteDto;
import com.cryptoviz.portfolio.entity.CryptoAsset;
import com.cryptoviz.portfolio.repository.CryptoAssetRepository;
import com.cryptoviz.portfolio.repository.TransactionRepository;
import com.cryptoviz.portfolio.repository.UserRepository;
import com.cryptoviz.portfolio.repository.WatchlistRepository;
import com.cryptoviz.portfolio.service.CoinGeckoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PortfolioIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CryptoAssetRepository assetRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private WatchlistRepository watchlistRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private CoinGeckoService coinGeckoService;

    private CoinQuoteDto btcQuote;

    @BeforeEach
    void setUp() {
        watchlistRepository.deleteAll();
        transactionRepository.deleteAll();
        userRepository.deleteAll();
        assetRepository.deleteAll();

        CryptoAsset btc = new CryptoAsset();
        btc.setCoinId("bitcoin");
        btc.setSymbol("BTC");
        btc.setName("Bitcoin");
        btc.setRank(1);
        btc.setColor("#f7931a");
        assetRepository.save(btc);

        btcQuote = new CoinQuoteDto(
                "bitcoin", "BTC", "Bitcoin", 1, "#f7931a",
                new BigDecimal("7000000.0000"),
                new BigDecimal("2.50"),
                new BigDecimal("6.00"),
                new BigDecimal("140000000000000.00"),
                new BigDecimal("3000000000000.00"),
                new BigDecimal("7100000.0000"),
                new BigDecimal("6800000.0000"),
                List.of(new BigDecimal("6800000"), new BigDecimal("7000000")),
                false,
                Instant.now()
        );

        when(coinGeckoService.getMarketCoins(anyString())).thenReturn(List.of(btcQuote));
        when(coinGeckoService.getCoinQuote("bitcoin")).thenReturn(btcQuote);
        when(coinGeckoService.getQuotesByIds(anyCollection())).thenReturn(Map.of("bitcoin", btcQuote));
        when(coinGeckoService.getCoinChart(anyString(), anyInt()))
                .thenReturn(List.of(new ChartPointDto(Instant.now(), new BigDecimal("7000000.00"))));
    }

    @Test
    void unauthenticatedRequestsToProtectedEndpointsReturn401() throws Exception {
        mockMvc.perform(get("/api/portfolio/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/transactions"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/watchlist"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicMarketEndpointAccessibleWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/market/coins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].coinId").value("bitcoin"))
                .andExpect(jsonPath("$[0].currentPriceInr").value(7000000));
    }

    @Test
    void fullUserFlowWithWeightedAveragePnlWatchlistAndUserIsolation() throws Exception {
        // 1. Register User A
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "user_alpha",
                                  "email": "alpha@example.com",
                                  "password": "Password#2026"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("user_alpha"))
                .andExpect(jsonPath("$.defaultCurrency").value("INR"))
                .andReturn();

        MockHttpSession alphaSession = (MockHttpSession) regResult.getRequest().getSession(false);
        assertNotNullSession(alphaSession);

        // 2. Verify /api/auth/me
        mockMvc.perform(get("/api/auth/me").session(alphaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alpha@example.com"));

        // 3. Log BUY #1: 0.50 BTC @ 5,000,000 + 0 fee = 2,500,000
        MvcResult buy1Res = mockMvc.perform(post("/api/transactions")
                        .session(alphaSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "BUY",
                                  "quantity": 0.50,
                                  "pricePerUnitInr": 5000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-01-10T10:00:00Z",
                                  "notes": "First tranche"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.txType").value("BUY"))
                .andReturn();

        long buy1Id = objectMapper.readTree(buy1Res.getResponse().getContentAsString()).get("id").asLong();

        // 4. Log BUY #2: 0.50 BTC @ 6,000,000 + 0 fee = 3,000,000 -> WAC = 5,500,000
        mockMvc.perform(post("/api/transactions")
                        .session(alphaSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "BUY",
                                  "quantity": 0.50,
                                  "pricePerUnitInr": 6000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-02-10T10:00:00Z",
                                  "notes": "Second tranche"
                                }
                                """))
                .andExpect(status().isCreated());

        // 5. Attempt oversell (1.20 BTC > 1.00 held) -> 400 Bad Request
        mockMvc.perform(post("/api/transactions")
                        .session(alphaSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "SELL",
                                  "quantity": 1.20,
                                  "pricePerUnitInr": 7000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-03-01T10:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Insufficient BTC holdings")));

        // 6. Valid SELL: 0.50 BTC @ 7,000,000 -> COGS = 2,750,000, Realised P/L = +750,000
        mockMvc.perform(post("/api/transactions")
                        .session(alphaSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "SELL",
                                  "quantity": 0.50,
                                  "pricePerUnitInr": 7000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-03-05T10:00:00Z",
                                  "notes": "Partial profit"
                                }
                                """))
                .andExpect(status().isCreated());

        // 7. Verify portfolio summary (0.50 BTC left @ 5,500,000 = 2,750,000 invested; value = 3,500,000; unrealised = 750,000; realised = 750,000)
        mockMvc.perform(get("/api/portfolio/summary").session(alphaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.summary.investedAmountInr").value(2750000.0))
                .andExpect(jsonPath("$.summary.currentValueInr").value(3500000.0))
                .andExpect(jsonPath("$.summary.unrealisedPnlInr").value(750000.0))
                .andExpect(jsonPath("$.summary.realisedPnlInr").value(750000.0))
                .andExpect(jsonPath("$.summary.netPnlInr").value(1500000.0));

        // 8. Toggle Watchlist & set alert
        mockMvc.perform(post("/api/watchlist/bitcoin")
                        .session(alphaSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.starred").value(true));

        mockMvc.perform(put("/api/watchlist/bitcoin/alert")
                        .session(alphaSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetPriceInr": 8000000,
                                  "alertCondition": "ABOVE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetPriceInr").value(8000000));

        // 9. Register User B & verify strict user-specific data isolation
        MvcResult betaReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "user_beta",
                                  "email": "beta@example.com",
                                  "password": "BetaPass#2026"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        MockHttpSession betaSession = (MockHttpSession) betaReg.getRequest().getSession(false);
        assertNotNullSession(betaSession);

        mockMvc.perform(get("/api/transactions").session(betaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/watchlist").session(betaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // User B cannot delete User A's transaction
        mockMvc.perform(delete("/api/transactions/" + buy1Id)
                        .session(betaSession)
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void loginWithEmailEmitsCsrfCookieAndRejectsBadPassword() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "charlie",
                                  "email": "charlie@example.com",
                                  "password": "Charlie#2026"
                                }
                                """))
                .andExpect(status().isCreated());

        // Invalid password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "usernameOrEmail": "charlie@example.com",
                                  "password": "WrongPassword"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // Valid login with email -> 200 & XSRF-TOKEN cookie emitted on subsequent GET
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "usernameOrEmail": "charlie@example.com",
                                  "password": "Charlie#2026"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginRes.getRequest().getSession(false);
        assertNotNullSession(session);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("XSRF-TOKEN"));
    }

    @Test
    void validationRejectsZeroQuantityNegativeValuesAndMalformedJson() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "validator_user",
                                  "email": "validator@example.com",
                                  "password": "ValidPass#2026"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);

        // Zero quantity -> 400
        mockMvc.perform(post("/api/transactions")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "BUY",
                                  "quantity": 0,
                                  "pricePerUnitInr": 5000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-01-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.quantity").exists());

        // Negative price and fee -> 400
        mockMvc.perform(post("/api/transactions")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "BUY",
                                  "quantity": 0.1,
                                  "pricePerUnitInr": -100,
                                  "feeInr": -5,
                                  "executedAt": "2026-01-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.pricePerUnitInr").exists())
                .andExpect(jsonPath("$.fieldErrors.feeInr").exists());

        // Invalid enum / malformed JSON -> 400 (not 500)
        mockMvc.perform(post("/api/transactions")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "SWAP",
                                  "quantity": 0.1,
                                  "pricePerUnitInr": 1000,
                                  "executedAt": "2026-01-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sellingAllHoldingsAndUnavailableMarketPricesKeepPortfolioAccessible() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "exit_user",
                                  "email": "exit@example.com",
                                  "password": "ExitPass#2026"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);

        // Buy 0.40 BTC @ 5,000,000 -> cost 2,000,000
        mockMvc.perform(post("/api/transactions")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "BUY",
                                  "quantity": 0.40,
                                  "pricePerUnitInr": 5000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-01-01T10:00:00Z"
                                }
                                """))
                .andExpect(status().isCreated());

        // Sell all 0.40 BTC @ 6,000,000 -> realised +400,000, held = 0
        mockMvc.perform(post("/api/transactions")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "coinId": "bitcoin",
                                  "txType": "SELL",
                                  "quantity": 0.40,
                                  "pricePerUnitInr": 6000000,
                                  "feeInr": 0,
                                  "executedAt": "2026-02-01T10:00:00Z"
                                }
                                """))
                .andExpect(status().isCreated());

        // Simulate CoinGecko unavailable (stale=true, price=0)
        CoinQuoteDto unavailableQuote = new CoinQuoteDto(
                "bitcoin", "BTC", "Bitcoin", 1, "#f7931a",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                List.of(), true, null
        );
        when(coinGeckoService.getQuotesByIds(anyCollection())).thenReturn(Map.of("bitcoin", unavailableQuote));

        mockMvc.perform(get("/api/portfolio/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stalePrices").value(true))
                .andExpect(jsonPath("$.summary.investedAmountInr").value(0.0))
                .andExpect(jsonPath("$.summary.realisedPnlInr").value(400000.0))
                .andExpect(jsonPath("$.holdings[0].heldQuantity").value(0.0));

        mockMvc.perform(get("/api/transactions").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    private void assertNotNullSession(MockHttpSession session) {
        if (session == null) {
            throw new AssertionError("Expected authenticated HTTP session");
        }
    }
}
