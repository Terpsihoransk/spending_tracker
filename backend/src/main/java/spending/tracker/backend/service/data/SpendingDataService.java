package spending.tracker.backend.service.data;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spending.tracker.backend.exception.type.ResourceNotFoundException;
import spending.tracker.backend.mapper.SpendingMapper;
import spending.tracker.backend.model.SpendingModel;
import spending.tracker.backend.repository.CategoryRepository;
import spending.tracker.backend.repository.SpendingRepository;
import spending.tracker.backend.repository.SubCategoryRepository;
import spending.tracker.backend.repository.UserRepository;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SpendingDataService {

    private final SpendingRepository spendingRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final SubCategoryRepository subCategoryRepository;
    private final SpendingMapper spendingMapper;

    @Transactional(readOnly = true)
    public List<SpendingModel> findAllByUserId(Long userId) {
        return spendingRepository.findByUser_IdWithAssociations(userId).stream()
                .map(spendingMapper::toModel)
                .toList();
    }

    @Transactional(readOnly = true)
    public SpendingModel findById(Long id) {
        return spendingRepository.findById(id)
                .map(spendingMapper::toModel)
                .orElseThrow(() -> new ResourceNotFoundException("Spending", "id", id));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<SpendingModel> findByUserIdAndClientId(Long userId, String clientId) {
        return spendingRepository.findByUser_IdAndClientId(userId, clientId)
                .map(spendingMapper::toModel);
    }

    @Transactional
    public SpendingModel save(SpendingModel spendingModel, Long userId) {
        var spending = spendingMapper.toEntity(spendingModel);
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        spending.setUser(user);

        var category = categoryRepository.findById(spendingModel.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category", "id", spendingModel.getCategoryId(), ResourceNotFoundException.CATEGORY_NOT_FOUND));
        spending.setCategory(category);

        if (spendingModel.getSubcategoryId() != null) {
            var subCategory = subCategoryRepository.findById(spendingModel.getSubcategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("SubCategory", "id", spendingModel.getSubcategoryId()));
            spending.setSubCategory(subCategory);
        }

        var savedSpending = spendingRepository.save(spending);
        // Маппинг выполняется внутри транзакции: open-in-view=false,
        // поэтому lazy-ассоциации нельзя читать после её завершения.
        return spendingMapper.toModel(savedSpending);
    }

    @Transactional
    public SpendingModel updateSpending(Long id, SpendingModel spendingModel) {
        // Загружаем управляемую сущность и меняем её поля вместо merge detached-копии:
        // после merge Hibernate возвращает сущность с lazy-прокси, которые нельзя
        // инициализировать вне транзакции (LazyInitializationException).
        var spending = spendingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Spending", "id", id));

        spending.setAmount(spendingModel.getAmount());
        spending.setDate(spendingModel.getDate());
        spending.setDescription(spendingModel.getDescription());

        var category = categoryRepository.findById(spendingModel.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category", "id", spendingModel.getCategoryId(), ResourceNotFoundException.CATEGORY_NOT_FOUND));
        spending.setCategory(category);

        if (spendingModel.getSubcategoryId() != null) {
            var subCategory = subCategoryRepository.findById(spendingModel.getSubcategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("SubCategory", "id", spendingModel.getSubcategoryId()));
            spending.setSubCategory(subCategory);
        } else {
            spending.setSubCategory(null);
        }

        return spendingMapper.toModel(spendingRepository.save(spending));
    }

    @Transactional
    public void deleteById(Long id) {
        if (!spendingRepository.existsById(id)) {
            throw new ResourceNotFoundException("Spending", "id", id);
        }
        spendingRepository.deleteById(id);
    }
}
