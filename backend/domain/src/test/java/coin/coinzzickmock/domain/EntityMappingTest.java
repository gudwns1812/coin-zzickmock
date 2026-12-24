package coin.coinzzickmock.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import coin.coinzzickmock.domain.coin.Coin;
import coin.coinzzickmock.domain.coin.CoinFixture;
import coin.coinzzickmock.domain.market.FundingSchedule;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.market.MarketStatus;
import jakarta.persistence.EntityManagerFactory;
import java.sql.SQLIntegrityConstraintViolationException;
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

/** 도메인 객체가 곧 JPA 엔티티이므로, 저장하고 다시 읽어도 같은 값인지 확인한다. */
@Tag("integration")
class EntityMappingTest {
    private EntityManagerFactory factory;

    @BeforeEach
    void createSchema() {
        factory = new HibernatePersistenceConfiguration("domain")
                .managedClasses(Coin.class, Market.class)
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
            assertThat(loaded.getPriceStep()).isEqualByComparingTo("0.00000001");
            assertThat(loaded.getQuantityStep()).isEqualByComparingTo("0.00000005");
            assertThat(loaded.getMinQuantity()).isEqualByComparingTo("0.00000010");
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
}
