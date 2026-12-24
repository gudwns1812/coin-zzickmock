package coin.coinzzickmock.domain.shared;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import org.hibernate.proxy.HibernateProxy;
import org.jspecify.annotations.Nullable;

@MappedSuperclass
public abstract class AbstractEntity {
    /** 저장하기 전에는 없다. */
    @Id
    @Getter
    private @Nullable Long id;

    /** 저장된 같은 엔티티인지 본다. 지연 로딩 프록시와 실제 객체도 같다고 본다. */
    @Override
    public final boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof AbstractEntity that) || entityClass(this) != entityClass(that)) {
            return false;
        }
        Long thisId = getId();
        return thisId != null && thisId.equals(that.getId());
    }

    /** 저장하면서 id가 생겨도 값이 바뀌지 않도록 클래스만 쓴다. */
    @Override
    public final int hashCode() {
        return entityClass(this).hashCode();
    }

    private static Class<?> entityClass(Object entity) {
        return entity instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : entity.getClass();
    }
}
