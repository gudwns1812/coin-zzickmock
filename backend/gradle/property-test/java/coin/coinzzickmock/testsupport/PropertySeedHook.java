package coin.coinzzickmock.testsupport;

import net.jqwik.api.lifecycle.AroundPropertyHook;
import net.jqwik.api.lifecycle.PropagationMode;
import net.jqwik.api.lifecycle.PropertyExecutionResult;
import net.jqwik.api.lifecycle.PropertyExecutor;
import net.jqwik.api.lifecycle.PropertyLifecycleContext;

/**
 * 모든 속성 기반 테스트에 {@code property.seed} 시스템 속성의 seed를 넣는다.
 *
 * <p>jqwik에는 전역 seed 설정이 없다. seed가 매번 바뀌면 CI 결과가 흔들리고 PIT 변이끼리 비교할 수 없다.
 * {@code META-INF/services}로 등록되므로 테스트에 따로 붙이지 않는다.
 */
public class PropertySeedHook implements AroundPropertyHook {
    @Override
    public PropertyExecutionResult aroundProperty(PropertyLifecycleContext context, PropertyExecutor property) {
        String seed = System.getProperty("property.seed");
        if (seed != null && context.attributes().seed().isEmpty()) {
            context.attributes().setSeed(seed);
        }
        return property.execute();
    }

    @Override
    public PropagationMode propagateTo() {
        return PropagationMode.ALL_DESCENDANTS;
    }
}
