package spending.tracker.backend.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import spending.tracker.backend.dto.SpendingRequest;
import spending.tracker.backend.dto.SpendingResponse;
import spending.tracker.backend.mapper.SpendingMapper;
import spending.tracker.backend.model.SpendingModel;
import spending.tracker.backend.model.UserModel;
import spending.tracker.backend.service.data.SpendingDataService;
import spending.tracker.backend.service.data.UserDataService;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SpendingServiceTest {

    private final SpendingDataService spendingDataService = mock(SpendingDataService.class);
    private final SpendingMapper spendingMapper = mock(SpendingMapper.class);
    private final UserDataService userDataService = mock(UserDataService.class);
    private final SpendingService service =
            new SpendingService(spendingDataService, spendingMapper, userDataService);

    private SpendingRequest request(String clientId) {
        var request = new SpendingRequest();
        request.setAmount(java.math.BigDecimal.TEN);
        request.setCategoryId(5L);
        request.setClientId(clientId);
        return request;
    }

    private UserModel user() {
        var user = new UserModel();
        user.setId(1L);
        user.setEmail("race@example.com");
        return user;
    }

    @Test
    @DisplayName("createSpending: при гонке по clientId возвращает существующую запись вместо 500")
    public void createSpending_raceOnClientId_returnsExisting() {
        var email = "race@example.com";
        var user = user();
        var request = request("race-client");
        var model = new SpendingModel();
        var existing = new SpendingModel();
        existing.setId(42L);
        existing.setClientId("race-client");
        var response = new SpendingResponse();
        response.setId(42L);
        response.setClientId("race-client");

        when(userDataService.findByEmail(email)).thenReturn(Optional.of(user));
        when(spendingDataService.findByUserIdAndClientId(1L, "race-client"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existing));
        when(spendingMapper.toModel(request, email)).thenReturn(model);
        when(spendingDataService.save(model, 1L))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));
        when(spendingMapper.toDto(existing)).thenReturn(response);

        assertThat(service.createSpending(request, email)).isSameAs(response);
    }

    @Test
    @DisplayName("createSpending: нарушение целостности не по clientId пробрасывается дальше")
    public void createSpending_otherIntegrityViolation_rethrows() {
        var email = "race@example.com";
        var user = user();
        var request = request("race-client");
        var model = new SpendingModel();

        when(userDataService.findByEmail(email)).thenReturn(Optional.of(user));
        when(spendingDataService.findByUserIdAndClientId(1L, "race-client"))
                .thenReturn(Optional.empty());
        when(spendingMapper.toModel(request, email)).thenReturn(model);
        when(spendingDataService.save(model, 1L))
                .thenThrow(new DataIntegrityViolationException("foreign key violation"));

        assertThatThrownBy(() -> service.createSpending(request, email))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
