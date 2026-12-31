package coin.coinzzickmock.domain;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.order.OrderFixture.size;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.BalanceChange;
import coin.coinzzickmock.domain.account.BalanceChangeType;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.account.OpenedAccount;
import coin.coinzzickmock.domain.account.Refill;
import coin.coinzzickmock.domain.account.TradingSetting;
import coin.coinzzickmock.domain.coin.Coin;
import coin.coinzzickmock.domain.coin.CoinFixture;
import coin.coinzzickmock.domain.comment.Comment;
import coin.coinzzickmock.domain.execution.Execution;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.FundingSchedule;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.market.MarketStatus;
import coin.coinzzickmock.domain.member.GoogleIdentity;
import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.member.MemberFixture;
import coin.coinzzickmock.domain.member.MemberRegisterInfo;
import coin.coinzzickmock.domain.member.PasswordCredential;
import coin.coinzzickmock.domain.member.PasswordEncoder;
import coin.coinzzickmock.domain.order.CancelReason;
import coin.coinzzickmock.domain.order.Cancellation;
import coin.coinzzickmock.domain.order.FeeType;
import coin.coinzzickmock.domain.order.Order;
import coin.coinzzickmock.domain.order.OrderPurpose;
import coin.coinzzickmock.domain.order.OrderStatus;
import coin.coinzzickmock.domain.order.Trigger;
import coin.coinzzickmock.domain.order.TriggerType;
import coin.coinzzickmock.domain.position.CloseReason;
import coin.coinzzickmock.domain.position.CloseResult;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionHistory;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.post.ContentImage;
import coin.coinzzickmock.domain.post.Post;
import coin.coinzzickmock.domain.post.PostCategory;
import coin.coinzzickmock.domain.post.PostContentFixture;
import coin.coinzzickmock.domain.post.PostFixture;
import coin.coinzzickmock.domain.post.PostLike;
import coin.coinzzickmock.domain.postimage.PostImage;
import coin.coinzzickmock.domain.postimage.PostImageStatus;
import coin.coinzzickmock.domain.shared.Email;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.hibernate.Hibernate;
import org.hibernate.engine.FetchTiming;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.hibernate.metamodel.mapping.internal.ToOneAttributeMapping;
import org.hibernate.tool.schema.Action;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 도메인 객체가 곧 JPA 엔티티이므로, 저장하고 다시 읽어도 같은 값인지 확인한다. */
@Tag("integration")
class EntityMappingTest {
    private static final Instant NOW = Instant.parse("2026-01-07T03:00:00Z");
    private EntityManagerFactory factory;

    @BeforeEach
    void createSchema() {
        factory = new HibernatePersistenceConfiguration("domain")
                .managedClasses(Coin.class, Market.class, Member.class, GoogleIdentity.class, PasswordCredential.class,
                        Account.class, Refill.class, TradingSetting.class, BalanceChange.class,
                        Position.class, PositionHistory.class, Order.class, Execution.class,
                        Post.class, Comment.class, PostLike.class, PostImage.class)
                .mappingFiles("META-INF/orm.xml")
                .jdbcUrl("jdbc:h2:mem:domain;MODE=MySQL")
                .schemaToolingAction(Action.CREATE_DROP)
                .createEntityManagerFactory();
    }

    @AfterEach
    void close() {
        factory.close();
    }

    @Test
    void 시장을_저장하고_다시_읽으면_값이_같고_코인은_지연_로딩된다() {
        Coin coin = CoinFixture.bitcoin();
        Market market = Market.register(coin, MarketFixture.info("0.00000001", "0.00000005", "0.00000010", 50));
        int hashBeforeSave = coin.hashCode();
        market.suspend();
        factory.runInTransaction(em -> {
            em.persist(coin);
            em.persist(market);
        });

        factory.runInTransaction(em -> {
            Market loaded = em.find(Market.class, market.getId());

            assertThat(loaded).isNotSameAs(market).isEqualTo(market);
            assertThat(loaded.getSymbol()).isEqualTo("BTCUSDT");
            assertThat(loaded.getPriceStep()).isEqualTo(price("0.00000001"));
            assertThat(loaded.getQuantityStep()).isEqualTo(quantity("0.00000005"));
            assertThat(loaded.getMinQuantity()).isEqualTo(quantity("0.00000010"));
            assertThat(loaded.getMaxLeverage()).isEqualTo(50);
            assertThat(loaded.getFundingSchedule()).isEqualTo(FundingSchedule.everyEightHours());
            assertThat(loaded.getStatus()).isEqualTo(MarketStatus.SUSPENDED);

            Coin proxy = loaded.getCoin();
            assertThat(Hibernate.isInitialized(proxy)).isFalse();
            assertThat(proxy.equals(coin)).isTrue();
            assertThat(coin.equals(proxy)).isTrue();
            assertThat(proxy.hashCode()).isEqualTo(coin.hashCode()).isEqualTo(hashBeforeSave);
            assertThat(Hibernate.isInitialized(proxy)).isFalse();
            assertThat(proxy.getSymbol()).isEqualTo("BTC");
            assertThat(proxy.getName()).isEqualTo("비트코인");
            assertThat(proxy.getEnglishName()).isEqualTo("Bitcoin");
            assertThat(proxy.getDescription()).isEqualTo("최초의 암호화폐");
            assertThat(proxy.getLogoUrl()).isEqualTo("https://example.com/btc.png");
            assertThat(em.createNativeQuery("select status from markets", String.class).getSingleResult())
                    .isEqualTo("SUSPENDED");

            // id가 같아도 종류가 다르면 다른 엔티티이고, 저장 전 객체끼리는 같지 않다.
            assertThat(coin.getId()).isEqualTo(market.getId());
            assertThat(coin.equals(market)).isFalse();
            assertThat(CoinFixture.bitcoin().equals(CoinFixture.bitcoin())).isFalse();
        });
    }

    /** orm.xml에 관계를 빠뜨리면 JPA 기본값인 즉시 로딩이 된다. */
    @Test
    void 모든_관계는_지연_로딩된다() {
        factory.unwrap(SessionFactoryImplementor.class).getMappingMetamodel().forEachEntityDescriptor(entity ->
                entity.forEachAttributeMapping(attribute -> {
                    if (attribute instanceof ToOneAttributeMapping relation) {
                        assertThat(relation.getMappedFetchOptions().getTiming())
                                .as(relation.getNavigableRole().getFullPath()).isEqualTo(FetchTiming.DELAYED);
                    }
                }));
    }

    @Test
    void 같은_심볼의_코인을_두_번_저장할_수_없다() {
        factory.runInTransaction(em -> em.persist(CoinFixture.bitcoin()));

        assertThatThrownBy(() -> factory.runInTransaction(em -> em.persist(CoinFixture.bitcoin())))
                .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
    }

    @Test
    void 한_코인에_시장을_두_개_저장할_수_없다() {
        Coin coin = CoinFixture.bitcoin();
        factory.runInTransaction(em -> {
            em.persist(coin);
            em.persist(Market.register(coin, MarketFixture.btcUsdtInfo()));
        });

        assertThatThrownBy(() -> factory.runInTransaction(
                em -> em.persist(Market.register(em.getReference(Coin.class, coin.getId()), MarketFixture.btcUsdtInfo()))))
                .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
    }

    @Test
    void 회원을_저장하고_다시_읽으면_로그인_방법까지_같다() {
        Member member = MemberFixture.passwordMember();
        member.linkGoogle(MemberFixture.google("google-1"));
        member.withdraw(NOW);
        factory.runInTransaction(em -> em.persist(member));

        factory.runInTransaction(em -> {
            Member loaded = em.find(Member.class, member.getId());

            assertThat(loaded).isNotSameAs(member).isEqualTo(member);
            assertThat(loaded.getName()).isEqualTo(member.getName());
            assertThat(loaded.getNickname()).isEqualTo(member.getNickname());
            assertThat(loaded.getEmail()).isEqualTo(member.getEmail());
            assertThat(loaded.getPhoneNumber()).isEqualTo(member.getPhoneNumber());
            assertThat(loaded.getWithdrawnAt()).isEqualTo(NOW);
            assertThat(loaded.getGoogleIdentity().getSubject()).isEqualTo("google-1");
            assertThat(loaded.getGoogleIdentity().getEmail()).isEqualTo(member.getGoogleIdentity().getEmail());
            assertThat(loaded.getPasswordCredential().getLoginId()).isEqualTo("trader");
            assertThat(loaded.getPasswordCredential().getPasswordHash())
                    .isEqualTo(member.getPasswordCredential().getPasswordHash());
            assertThat(em.createNativeQuery("select concat(role, ' ', status) from members", String.class)
                    .getSingleResult()).isEqualTo("USER WITHDRAWN");
        });
    }

    @Test
    void 탈퇴한_회원의_아이디와_구글_계정도_다시_쓸_수_없다() {
        Member withPassword = MemberFixture.passwordMember();
        Member withGoogle = MemberFixture.googleMember();
        withPassword.withdraw(NOW);
        withGoogle.withdraw(NOW);
        factory.runInTransaction(em -> {
            em.persist(withPassword);
            em.persist(withGoogle);
        });

        assertDuplicate(MemberFixture.passwordMember());
        assertDuplicate(MemberFixture.googleMember());
    }

    @Test
    void 계좌를_저장하고_다시_읽으면_돈과_리필과_거래_설정이_같다() {
        Market market = persistMarket();
        Account account = persistAccount();
        factory.runInTransaction(em -> {
            Account loaded = em.find(Account.class, account.getId());
            loaded.applyOpen(MarginMode.CROSS, usdt("10.00000001"), usdt("0.00000003"), 1L, NOW);
            loaded.applyClose(MarginMode.CROSS, usdt("-5"), usdt("10.00000001"), Usdt.ZERO, 1L, NOW);
            loaded.refill(NOW);
            loaded.applyOpen(MarginMode.CROSS, usdt("10.00000001"), usdt("0.00000003"), 1L, NOW);
            loaded.reserveForOrder(usdt("0.00000002"));
            loaded.changeMarginMode(em.find(Market.class, market.getId()), MarginMode.ISOLATED);
            loaded.changeLeverage(em.find(Market.class, market.getId()), 20);
        });

        factory.runInTransaction(em -> {
            Account loaded = em.find(Account.class, account.getId());

            assertThat(loaded.getMember()).isEqualTo(account.getMember());
            assertThat(loaded.getBalance()).isEqualTo(usdt("99999.99999997"));
            assertThat(loaded.getPositionMargin()).isEqualTo(usdt("10.00000001"));
            assertThat(loaded.getOrderMargin()).isEqualTo(usdt("0.00000002"));
            assertThat(loaded.remainingRefillCount(NOW)).isZero();
            assertThat(loaded.remainingRefillCount(NOW.plus(Duration.ofDays(7)))).isOne();
            TradingSetting setting = loaded.tradingSettingOf(market);
            assertThat(setting.getMarginMode()).isEqualTo(MarginMode.ISOLATED);
            assertThat(setting.getLeverage()).isEqualTo(20);
            assertThat(em.createNativeQuery("select margin_mode from trading_settings", String.class)
                    .getSingleResult()).isEqualTo("ISOLATED");
        });
    }

    @Test
    void 열린_포지션을_저장하고_다시_읽으면_값이_같고_종료_결과는_없다() {
        Position position = persistPosition();

        factory.runInTransaction(em -> {
            Position loaded = em.find(Position.class, position.getId());

            assertThat(loaded.getAccount()).isEqualTo(position.getAccount());
            assertThat(loaded.getMarket()).isEqualTo(position.getMarket());
            assertThat(loaded.getQuantity()).isEqualTo(quantity("0.0003"));
            assertThat(loaded.getEntryPrice()).isEqualTo(price("100.00000001"));
            assertThat(loaded.getLeverage()).isEqualTo(10);
            assertThat(loaded.getHistory().getOpenFee()).isEqualTo(usdt("0.00000003"));
            assertThat(loaded.getHistory().getFundingCost()).isEqualTo(Usdt.ZERO);
            assertThat(loaded.getHistory().getOpenedAt()).isEqualTo(NOW);
            assertThat(loaded.getHistory().getCloseResult()).isNull();
            assertThat(em.createNativeQuery("select concat(side, ' ', margin_mode, ' ', status) from positions",
                    String.class).getSingleResult()).isEqualTo("SHORT CROSS OPEN");
        });
    }

    @Test
    void 포지션을_나눠_닫아_저장하면_기록까지_함께_저장된다() {
        Position position = persistPosition();
        factory.runInTransaction(em -> em.find(Position.class, position.getId()).reduce(quantity("0.0001"),
                price("99.99999999"), usdt("0.00000001"), CloseReason.TAKE_PROFIT, NOW));
        PositionHistory history = factory.callInTransaction(em -> {
            Position loaded = em.find(Position.class, position.getId());
            loaded.reduce(quantity("0.0002"), price("90"), usdt("0.00000001"),
                    CloseReason.STOP_LOSS, NOW.plusSeconds(1));
            return loaded.getHistory();
        });

        factory.runInTransaction(em -> {
            Position loaded = em.find(Position.class, position.getId());

            assertThat(loaded.isOpen()).isFalse();
            assertThat(loaded.getQuantity()).isEqualTo(CoinQuantity.ZERO);
            assertThat(loaded.getClosedQuantity()).isEqualTo(quantity("0.0003"));
            assertThat(loaded.getHistory().getClosedValue()).isEqualTo(usdt("0.028"));
            assertThat(loaded.getRealizedPnl()).isEqualTo(usdt("0.002"));
            assertThat(loaded.getHistory().getCloseFee()).isEqualTo(usdt("0.00000002"));
            assertThat(loaded.getHistory()).isEqualTo(history);
            assertThat(loaded.getHistory().getCloseResult().closedAt()).isEqualTo(NOW.plusSeconds(1));
            assertThat(loaded.getHistory().getCloseResult().averageExitPrice()).isEqualTo(price("93.33333333"));
            assertThat(loaded.getHistory().getCloseResult().netPnl()).isEqualTo(usdt("0.00199995"));
            // 0.00199995 / 증거금 0.003
            assertThat(loaded.getHistory().getCloseResult().roi()).isEqualByComparingTo("0.66665");
            assertThat(em.createNativeQuery("select close_reason from position_histories", String.class)
                    .getSingleResult()).isEqualTo("STOP_LOSS");
        });
    }

    @Test
    void 한_회원은_계좌를_하나만_가진다() {
        Account account = persistAccount();

        assertDuplicate(em -> em.persist(Account.open(em.find(Member.class, account.getMember().getId()), NOW).account()));
    }

    @Test
    void 잔고_내역을_저장하고_다시_읽으면_값이_같다() {
        OpenedAccount opened = persistOpened();
        Account account = opened.account();
        BalanceChange change = account.applyOpen(MarginMode.CROSS, usdt("1"), usdt("0.00000001"), 7L, NOW).getFirst();
        factory.runInTransaction(em -> em.persist(change));

        factory.runInTransaction(em -> {
            BalanceChange loaded = em.find(BalanceChange.class, change.getId());

            assertThat(loaded.getAccount()).isEqualTo(account);
            assertThat(loaded.getAmount()).isEqualTo(usdt("-0.00000001"));
            assertThat(loaded.getBalanceAfter()).isEqualTo(usdt("99999.99999999"));
            assertThat(loaded.getOrderId()).isEqualTo(7L);
            assertThat(loaded.getDate()).isEqualTo(change.getDate());
            assertThat(loaded.getOccurredAt()).isEqualTo(NOW);
            assertThat(em.find(BalanceChange.class, opened.signUp().getId()).getOrderId()).isNull();
            assertThat(em.createNativeQuery("select type from balance_changes order by id", String.class)
                    .getResultList()).isEqualTo(List.of("SIGN_UP", "FEE"));
        });
    }

    @Test
    void 한_번_쓴_잔고_내역은_값을_바꿔도_DB에서_바뀌지_않는다() {
        BalanceChange signUp = persistOpened().signUp();
        String sql = "select * from balance_changes";
        Object[] before = factory.callInTransaction(em -> (Object[]) em.createNativeQuery(sql, Object[].class)
                .getSingleResult());

        factory.runInTransaction(em -> {
            Account other = Account.open(MemberFixture.passwordMember("other"), NOW).account();
            em.persist(other.getMember());
            em.persist(other);
            BalanceChange loaded = em.find(BalanceChange.class, signUp.getId());
            Map.of("account", other, "type", BalanceChangeType.PNL, "amount", usdt("1"),
                    "balanceAfter", usdt("1"), "orderId", 9L, "date", LocalDate.EPOCH, "occurredAt", Instant.EPOCH)
                    .forEach((field, value) -> ReflectionTestUtils.setField(loaded, field, value));
        });

        factory.runInTransaction(em -> assertThat((Object[]) em.createNativeQuery(sql, Object[].class)
                .getSingleResult()).containsExactly(before));
    }

    @Test
    void 한_계좌에_같은_시장의_거래_설정을_두_개_저장할_수_없다() {
        Market market = persistMarket();
        Account account = persistAccount();
        Account another = Account.open(MemberFixture.passwordMember("another"), NOW).account();
        account.changeLeverage(market, 20);
        another.changeLeverage(market, 30);

        assertDuplicate(em -> {
            List<Object> settings = tradingSettings(em.merge(account));
            settings.addAll(tradingSettings(another));
        });
    }

    @Test
    void 아주_큰_금액도_그대로_저장한다() {
        Usdt huge = usdt("99999999999999999999.99999999");
        Account account = persistAccount();
        List<String> columns = List.of("balance", "positionMargin", "isolatedMargin", "orderMargin");
        BalanceChange change = account.applyOpen(MarginMode.CROSS, usdt("1"), usdt("1"), 1L, NOW).getFirst();
        columns.forEach(field -> ReflectionTestUtils.setField(account, field, huge));
        List.of("amount", "balanceAfter").forEach(field -> ReflectionTestUtils.setField(change, field, huge));
        factory.runInTransaction(em -> {
            em.merge(account);
            em.persist(change);
        });

        factory.runInTransaction(em -> {
            Account loaded = em.find(Account.class, account.getId());
            BalanceChange loadedChange = em.find(BalanceChange.class, change.getId());

            assertThat(List.of(loaded.getBalance(), loaded.getPositionMargin(), loaded.getIsolatedMargin(),
                    loaded.getOrderMargin(),
                    loadedChange.getAmount(), loadedChange.getBalanceAfter())).containsOnly(huge);
        });
    }

    @Test
    void 포지션의_아주_큰_숫자도_소수_끝자리까지_그대로_저장한다() {
        String huge = "99999999999999999999.99999999";
        Map<String, Object> columns = Map.of("quantity", quantity(huge), "entryPrice", price(huge),
                "closedQuantity", quantity(huge), "realizedPnl", usdt(huge));
        Map<String, Object> historyColumns = Map.of("openFee", usdt(huge), "closeFee", usdt(huge),
                "fundingCost", usdt(huge), "closedValue", usdt(huge),
                "closeResult", new CloseResult(
                        NOW, price(huge), usdt(huge), new BigDecimal(huge), CloseReason.LIQUIDATION));
        Position position = persistPosition();
        factory.runInTransaction(em -> {
            Position loaded = em.find(Position.class, position.getId());
            loaded.reduce(loaded.getQuantity(), price("1"), Usdt.ZERO, CloseReason.MANUAL, NOW);
            columns.forEach((field, value) -> ReflectionTestUtils.setField(loaded, field, value));
            Object history = Hibernate.unproxy(loaded.getHistory());
            historyColumns.forEach((field, value) -> ReflectionTestUtils.setField(history, field, value));
        });

        factory.runInTransaction(em -> {
            Position loaded = em.find(Position.class, position.getId());
            PositionHistory history = (PositionHistory) Hibernate.unproxy(loaded.getHistory());

            assertThat(columns).allSatisfy((field, value) ->
                    assertThat(ReflectionTestUtils.getField(loaded, field)).as(field).isEqualTo(value));
            assertThat(historyColumns).allSatisfy((field, value) ->
                    assertThat(ReflectionTestUtils.getField(history, field)).as(field).isEqualTo(value));
        });
    }

    @Test
    void 대기하는_지정가_주문을_저장하고_다시_읽으면_값이_같다() {
        String huge = "99999999999999999999.99999999";
        Order order = Order.open(persistAccount(), persistMarket(), PositionSide.SHORT,
                quantity("0.0003"), price("100.1"), NOW);
        order.reserve(usdt("1"));
        order.changeLimitPrice(price("100.2"), NOW.plusSeconds(1));
        Map<String, Object> columns = Map.of("quantity", quantity(huge), "limitPrice", price(huge),
                "reservedAmount", usdt(huge));
        columns.forEach((field, value) -> ReflectionTestUtils.setField(order, field, value));
        factory.runInTransaction(em -> em.persist(order));

        factory.runInTransaction(em -> {
            Order loaded = em.find(Order.class, order.getId());

            assertThat(columns).allSatisfy((field, value) ->
                    assertThat(ReflectionTestUtils.getField(loaded, field)).as(field).isEqualTo(value));
            assertThat(loaded.getAccount()).isEqualTo(order.getAccount());
            assertThat(loaded.getMarket()).isEqualTo(order.getMarket());
            assertThat(loaded.getLimitPriceSetAt()).isEqualTo(NOW.plusSeconds(1));
            assertThat(loaded.getOrderedAt()).isEqualTo(NOW);
            assertThat((Object[]) em.createNativeQuery(
                    "select side, purpose, status from orders", Object[].class).getSingleResult())
                    .containsExactly("SHORT", "OPEN", "PENDING");
        });
    }

    @Test
    void 전부_닫는_익절은_수량_없이_저장하고_체결에_닫은_수량을_남긴다() {
        String huge = "99999999999999999999.99999999";
        Position position = persistPosition();
        Order order = Order.takeProfit(position, price("90"), null, price("100"), NOW);
        ReflectionTestUtils.setField(order, "trigger", new Trigger(TriggerType.TAKE_PROFIT, price(huge)));
        factory.runInTransaction(em -> em.persist(order));

        factory.runInTransaction(em -> {
            Order loaded = em.find(Order.class, order.getId());

            assertThat(loaded.getQuantity()).isNull();
            assertThat(loaded.getLimitPrice()).isNull();
            assertThat(loaded.getReservedAmount()).isNull();
            assertThat(loaded.getTrigger()).isEqualTo(new Trigger(TriggerType.TAKE_PROFIT, price(huge)));
            assertThat(loaded.getPurpose()).isEqualTo(OrderPurpose.CLOSE);

            loaded.fillTriggered(price("1"));
            em.persist(Execution.ofImmediate(loaded, em.find(Position.class, position.getId()), price("1"), NOW));
        });

        factory.runInTransaction(em -> {
            Order loaded = em.find(Order.class, order.getId());

            assertThat(loaded.getStatus()).isEqualTo(OrderStatus.FILLED);
            assertThat(loaded.getQuantity()).isNull();
            Execution execution = em.createQuery("select e from Execution e", Execution.class).getSingleResult();
            assertThat(execution.getOrder()).isEqualTo(order);
            assertThat(execution.getQuantity()).isEqualTo(quantity("0.0003"));
        });
    }

    @Test
    void 발동_조건과_취소가_없는_주문은_다른_테이블에_행을_남기지_않는다() {
        Order order = Order.open(
                persistAccount(), persistMarket(), PositionSide.LONG, quantity("0.0003"), null, NOW);
        factory.runInTransaction(em -> em.persist(order));

        factory.runInTransaction(em -> em.find(Order.class, order.getId()).fillNow(price("100")));

        factory.runInTransaction(em -> {
            Order loaded = em.find(Order.class, order.getId());

            assertThat(loaded.getStatus()).isEqualTo(OrderStatus.FILLED);
            assertThat(loaded.getTrigger()).isNull();
            assertThat(loaded.getCancellation()).isNull();
            assertThat(strings(em, "select order_id from order_triggers")).isEmpty();
            assertThat(strings(em, "select order_id from order_cancellations")).isEmpty();
        });
    }

    @Test
    void 익절을_걸고_취소하면_발동_조건과_취소가_한_행씩_남는다() {
        Order order = Order.takeProfit(persistPosition(), price("90"), quantity("0.0002"), price("100"), NOW);
        factory.runInTransaction(em -> em.persist(order));

        factory.runInTransaction(em ->
                em.find(Order.class, order.getId()).cancel(CancelReason.CLOSE_QUANTITY_EXCEEDED, NOW.plusSeconds(1)));

        factory.runInTransaction(em -> {
            Order loaded = em.find(Order.class, order.getId());
            String id = String.valueOf(order.getId());

            assertThat(loaded.getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(loaded.getQuantity()).isEqualTo(quantity("0.0002"));
            assertThat(loaded.getTrigger()).isEqualTo(new Trigger(TriggerType.TAKE_PROFIT, price("90")));
            assertThat(loaded.getCancellation())
                    .isEqualTo(new Cancellation(CancelReason.CLOSE_QUANTITY_EXCEEDED, NOW.plusSeconds(1)));
            assertThat(strings(em, "select concat(order_id, ' ', type) from order_triggers"))
                    .containsExactly(id + " TAKE_PROFIT");
            assertThat(strings(em, "select concat(order_id, ' ', reason) from order_cancellations"))
                    .containsExactly(id + " CLOSE_QUANTITY_EXCEEDED");
        });
    }

    @Test
    void 체결을_저장하고_다시_읽으면_값이_같다() {
        String huge = "99999999999999999999.99999999";
        Map<String, Object> columns = Map.of(
                "quantity", quantity(huge), "price", price(huge), "fee", usdt(huge), "pnl", usdt("-" + huge));
        Execution execution = execution(persistPosition());
        columns.forEach((field, value) -> ReflectionTestUtils.setField(execution, field, value));
        persistExecution(execution);

        factory.runInTransaction(em -> {
            Execution loaded = em.find(Execution.class, execution.getId());

            assertThat(columns).allSatisfy((field, value) ->
                    assertThat(ReflectionTestUtils.getField(loaded, field)).as(field).isEqualTo(value));
            assertThat(loaded.getOrder()).isEqualTo(execution.getOrder());
            assertThat(loaded.getPosition()).isEqualTo(execution.getPosition());
            assertThat(loaded.getExecutedAt()).isEqualTo(NOW);
            assertThat(strings(em, "select fee_type from executions")).containsExactly("TAKER");
        });
    }

    @Test
    void 한_번_쓴_체결은_값을_바꿔도_DB에서_바뀌지_않는다() {
        Position position = persistPosition();
        Execution execution = execution(position);
        Order other = Order.close(position, size("0.0003"), null, NOW);
        persistExecution(execution);
        Position otherPosition = Position.open(position.getAccount(), position.getMarket(), PositionSide.LONG,
                quantity("0.0003"), price("100"), Usdt.ZERO, NOW);
        factory.runInTransaction(em -> {
            em.persist(other);
            em.persist(otherPosition);
        });
        String sql = "select * from executions";
        Object[] before = factory.callInTransaction(em -> (Object[]) em.createNativeQuery(sql, Object[].class)
                .getSingleResult());

        factory.runInTransaction(em -> {
            Execution loaded = em.find(Execution.class, execution.getId());
            Map.of("order", em.find(Order.class, other.getId()),
                    "position", em.find(Position.class, otherPosition.getId()),
                    "quantity", quantity("1"), "price", price("2"),
                    "fee", usdt("1"), "feeType", FeeType.MAKER, "pnl", usdt("1"), "executedAt", Instant.EPOCH)
                    .forEach((field, value) -> ReflectionTestUtils.setField(loaded, field, value));
        });

        factory.runInTransaction(em -> assertThat((Object[]) em.createNativeQuery(sql, Object[].class)
                .getSingleResult()).containsExactly(before));
    }

    @Test
    void 한_주문에_체결을_두_개_저장할_수_없다() {
        Execution first = execution(persistPosition());
        Execution second = Execution.ofImmediate(first.getOrder(), first.getPosition(), price("1"), NOW);
        persistExecution(first);

        assertDuplicate(second);
    }

    @Test
    void 포지션_없는_체결은_저장할_수_없다() {
        Execution execution = execution(persistPosition());
        ReflectionTestUtils.setField(execution, "position", null);

        assertThatThrownBy(() -> persistExecution(execution)).hasStackTraceContaining("Execution.position");
    }

    @Test
    void 길이가_가장_긴_회원_정보를_저장할_수_있다() {
        MemberRegisterInfo info = new MemberRegisterInfo("가".repeat(100), "𠀀".repeat(30),
                new Email("a".repeat(243) + "@example.com"), "0".repeat(30));
        PasswordEncoder encoder = new PasswordEncoder() {
            @Override
            public String encode(String password) {
                return "h".repeat(255);
            }

            @Override
            public boolean matches(String password, String passwordHash) {
                return false;
            }
        };
        Member member = Member.registerWithPassword(info, "a".repeat(64), "password1", encoder);
        member.linkGoogle(GoogleIdentity.of("s".repeat(255), info.email()));

        factory.runInTransaction(em -> em.persist(member));

        factory.runInTransaction(em ->
                assertThat(em.find(Member.class, member.getId()).getNickname()).isEqualTo(info.nickname()));
    }

    @Test
    void 글을_저장하고_다시_읽으면_값이_같다() {
        Post post = persistPost();
        factory.runInTransaction(em -> em.find(Post.class, post.getId()).delete(
                em.find(Member.class, post.getAuthor().getId()), NOW.plusSeconds(1)));

        factory.runInTransaction(em -> {
            Post loaded = em.find(Post.class, post.getId());

            assertThat(loaded.getAuthor()).isEqualTo(post.getAuthor());
            assertThat(loaded.getCategory()).isEqualTo(PostCategory.CHAT);
            assertThat(loaded.getTitle()).isEqualTo(post.getTitle());
            assertThat(loaded.getContent()).isEqualTo(post.getContent());
            assertThat(loaded.getViewCount()).isZero();
            assertThat(loaded.getCreatedAt()).isEqualTo(post.getCreatedAt());
            assertThat(loaded.getDeletedAt()).isEqualTo(NOW.plusSeconds(1));
        });
    }

    @Test
    void 가장_큰_본문과_가장_긴_제목과_댓글을_저장할_수_있다() {
        PostContentFixture content = PostContentFixture.ofDocument("가".repeat(87_381) + "a",
                PostContentFixture.document(PostContentFixture.text("글")));
        Post post = Post.write(persistMember(), PostCategory.CHAT, "가".repeat(200),
                content.json(), content.reader(), NOW);
        Comment comment = Comment.write(post, post.getAuthor(), "가".repeat(1_000), NOW);
        factory.runInTransaction(em -> {
            em.persist(post);
            em.persist(comment);
        });

        factory.runInTransaction(em -> {
            assertThat(em.find(Post.class, post.getId()).getContent().json()).isEqualTo(content.json());
            assertThat(em.find(Comment.class, comment.getId()).getContent()).hasSize(1_000);
        });
    }

    /** H2의 text에는 크기 제한이 없어, 저장해 보는 것으로는 MySQL의 64KB 제한을 알 수 없다. */
    @Test
    void 글_본문은_64KB를_넘을_수_있는_열에_저장한다() {
        List<String> definitions = new ArrayList<>();
        factory.unwrap(SessionFactoryImplementor.class).getMappingMetamodel().getEntityDescriptor(Post.class)
                .forEachSelectable((index, column) -> {
                    if (column.getSelectionExpression().equals("content")) {
                        definitions.add(column.getColumnDefinition());
                    }
                });

        assertThat(definitions).containsExactly("mediumtext");
    }

    @Test
    void 글을_고쳐_저장해도_그사이_오른_조회수를_덮어쓰지_않는다() {
        Post post = persistPost();
        PostContentFixture content = PostContentFixture.content(PostContentFixture.text("고친 글"));

        factory.runInTransaction(em -> {
            Post loaded = em.find(Post.class, post.getId());
            em.createNativeQuery("update posts set view_count = view_count + 1").executeUpdate();
            loaded.edit(loaded.getAuthor(), PostCategory.CHART_ANALYSIS, "새 제목", content.json(), content.reader());
        });

        factory.runInTransaction(em -> {
            Post loaded = em.find(Post.class, post.getId());
            assertThat(loaded.getTitle()).isEqualTo("새 제목");
            assertThat(loaded.getCategory()).isEqualTo(PostCategory.CHART_ANALYSIS);
            assertThat(loaded.getContent().json()).isEqualTo(content.json());
            assertThat(loaded.getViewCount()).isEqualTo(1);
        });
    }

    @Test
    void 댓글을_저장하고_다시_읽으면_값이_같다() {
        Post post = persistPost();
        Comment comment = Comment.write(post, post.getAuthor(), "댓글", NOW);
        factory.runInTransaction(em -> em.persist(comment));
        factory.runInTransaction(em -> {
            Comment loaded = em.find(Comment.class, comment.getId());
            loaded.delete(loaded.getAuthor(), NOW.plusSeconds(1));
        });

        factory.runInTransaction(em -> {
            Comment loaded = em.find(Comment.class, comment.getId());

            assertThat(loaded.getPost()).isEqualTo(post);
            assertThat(loaded.getAuthor()).isEqualTo(post.getAuthor());
            assertThat(loaded.getContent()).isEqualTo("댓글");
            assertThat(loaded.getCreatedAt()).isEqualTo(NOW);
            assertThat(loaded.getDeletedAt()).isEqualTo(NOW.plusSeconds(1));
        });
    }

    @Test
    void 좋아요는_한_회원이_한_글에_한_번만_저장되고_지우면_다시_누를_수_있다() {
        Post post = persistPost();
        Post another = PostFixture.post(post.getAuthor());
        Member other = MemberFixture.passwordMember("other");
        PostLike like = post.like(post.getAuthor());
        factory.runInTransaction(em -> {
            em.persist(another);
            em.persist(other);
            em.persist(like);
            em.persist(another.like(post.getAuthor()));
            em.persist(post.like(other));
        });

        assertDuplicate(post.like(post.getAuthor()));

        factory.runInTransaction(em -> {
            PostLike loaded = em.find(PostLike.class, like.getId());
            assertThat(loaded.getPost()).isEqualTo(post);
            assertThat(loaded.getMember()).isEqualTo(post.getAuthor());
            em.remove(loaded);
        });
        factory.runInTransaction(em -> em.persist(post.like(post.getAuthor())));
    }

    @Test
    void 글_이미지를_저장하고_다시_읽으면_값이_같고_붙였다_뗄_수_있다() {
        Post post = persistPost();
        ContentImage chart = PostContentFixture.contentImage("chart");
        PostImage image = PostImage.prepare(post.getAuthor(), chart.objectKey(), chart.url());
        factory.runInTransaction(em -> em.persist(image));
        factory.runInTransaction(em ->
                em.find(PostImage.class, image.getId()).attachTo(em.find(Post.class, post.getId()), chart));

        factory.runInTransaction(em -> {
            PostImage loaded = em.find(PostImage.class, image.getId());

            assertThat(loaded.getUploader()).isEqualTo(post.getAuthor());
            assertThat(loaded.getPost()).isEqualTo(post);
            assertThat(loaded.getObjectKey()).isEqualTo(chart.objectKey());
            assertThat(loaded.getUrl()).isEqualTo(chart.url());
            assertThat(loaded.getStatus()).isEqualTo(PostImageStatus.ATTACHED);
            loaded.attachTo(em.getReference(Post.class, post.getId()), chart);
            loaded.detach();
        });

        factory.runInTransaction(em -> {
            PostImage loaded = em.find(PostImage.class, image.getId());
            assertThat(loaded.getPost()).isNull();
            assertThat(loaded.getStatus()).isEqualTo(PostImageStatus.ORPHANED);
        });
    }

    @Test
    void 이름이_같은_글_이미지를_두_번_저장할_수_없다() {
        Member uploader = persistMember();
        factory.runInTransaction(em -> em.persist(PostImage.prepare(uploader, "a", "https://a.com/1")));

        assertDuplicate(PostImage.prepare(uploader, "a", "https://a.com/2"));
    }

    /** orm.xml에서 nullable="false"를 빠뜨리면 여기에 나타난다. HTE_로 시작하는 것은 Hibernate의 임시 테이블이다. */
    @Test
    void 비워_둘_수_있는_열은_정해진_것뿐이다() {
        factory.runInTransaction(em -> assertThat(strings(em, """
                select lower(concat(table_name, '.', column_name)) from information_schema.columns
                where table_schema = 'PUBLIC' and is_nullable = 'YES' and table_name not like 'HTE%'"""))
                .containsExactlyInAnyOrder("members.withdrawn_at", "members.google_identity_id",
                        "members.password_credential_id", "balance_changes.order_id",
                        "position_histories.closed_at", "position_histories.average_exit_price",
                        "position_histories.net_pnl", "position_histories.roi", "position_histories.close_reason",
                        "orders.quantity", "orders.limit_price", "orders.limit_price_set_at",
                        "orders.reserved_amount", "executions.pnl",
                        "posts.deleted_at", "comments.deleted_at", "post_images.post_id"));
    }

    @Test
    void 잔고_내역은_계좌와_날짜로_찾는_인덱스가_있다() {
        factory.runInTransaction(em -> assertThat(strings(em, """
                select lower(column_name) from information_schema.index_columns
                where table_name = 'BALANCE_CHANGES' and index_name in (
                    select index_name from information_schema.index_columns where column_name = 'CHANGE_DATE')
                order by ordinal_position"""))
                .containsExactly("account_id", "change_date"));
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(EntityManager em, String sql) {
        return em.createNativeQuery(sql, String.class).getResultList();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> tradingSettings(Account account) {
        return (List<Object>) ReflectionTestUtils.getField(account, "tradingSettings");
    }

    private OpenedAccount persistOpened() {
        OpenedAccount opened = Account.open(MemberFixture.passwordMember(), NOW);
        factory.runInTransaction(em -> {
            em.persist(opened.account().getMember());
            em.persist(opened.account());
            em.persist(opened.signUp());
        });
        return opened;
    }

    private Member persistMember() {
        Member member = MemberFixture.passwordMember();
        factory.runInTransaction(em -> em.persist(member));
        return member;
    }

    private Post persistPost() {
        Post post = PostFixture.post(persistMember());
        factory.runInTransaction(em -> em.persist(post));
        return post;
    }

    private Market persistMarket() {
        Coin coin = CoinFixture.bitcoin();
        Market market = Market.register(coin, MarketFixture.btcUsdtInfo());
        factory.runInTransaction(em -> {
            em.persist(coin);
            em.persist(market);
        });
        return market;
    }

    private static Execution execution(Position position) {
        Order order = Order.close(position, size("0.0003"), null, NOW);
        order.fillNow(price("1"));
        return Execution.ofImmediate(order, position, price("1"), NOW);
    }

    private void persistExecution(Execution execution) {
        factory.runInTransaction(em -> {
            em.persist(execution.getOrder());
            em.persist(execution);
        });
    }

    private Position persistPosition() {
        Position position = Position.open(persistAccount(), persistMarket(), PositionSide.SHORT,
                quantity("0.0003"), price("100.00000001"), usdt("0.00000003"), NOW);
        factory.runInTransaction(em -> em.persist(position));
        return position;
    }

    private Account persistAccount() {
        return persistOpened().account();
    }

    private void assertDuplicate(Object entity) {
        assertDuplicate(em -> em.persist(entity));
    }

    private void assertDuplicate(Consumer<EntityManager> save) {
        assertThatThrownBy(() -> factory.runInTransaction(save))
                .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
    }
}
