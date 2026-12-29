# API Specification — Spending Tracker Backend

**Version**: v0.0.1  
**Base URL**: `http://localhost:8081/api/v1`  
**Swagger UI**: `http://localhost:8081/swagger-ui/index.html`  

---

## Общие требования

### Аутентификация
Все запросы (кроме создания пользователя) требуют заголовок:

```
X-User-Email: user@example.com
```

Email валидируется через `ValidEmailHeader` аннотацией.

### Формат данных
- **Request/Response**: JSON
- **Даты**: `YYYY-MM-DD` (ISO LocalDate)
- **Суммы**: `BigDecimal` (строка в JSON)

---

## Модуль User (`/user`)

### POST `/user`
Создание нового пользователя

**Request Body** — [`UserRequest`](../backend/src/main/java/spending/tracker/backend/dto/UserRequest.java):
```json
{
  "email": "user@example.com"
}
```

**Response** — [`UserResponse`](../backend/src/main/java/spending/tracker/backend/dto/UserResponse.java) (200 OK):
```json
{
  "id": 1,
  "email": "user@example.com"
}
```

**Ошибки**:
- `400` — валидация (некорректный email, пустые поля)

Поле `googleSheetsId` удалено из контракта: старый клиент может прислать его в теле запроса (`{"email": "user@example.com", "googleSheetsId": "sheet123"}`), неизвестное поле игнорируется, ответ `200 OK` — `UserResponse` только с `id` и `email`.

---

### GET `/user`
Получение списка всех пользователей

**Response** — массив [`UserResponse`](../backend/src/main/java/spending/tracker/backend/dto/UserResponse.java) (200 OK):
```json
[
  {
    "id": 1,
    "email": "user@example.com"
  }
]
```

В каждом элементе ответа только `id` и `email`; поле `googleSheetsId` отсутствует у всех пользователей списка.

---

## Модуль Category (`/categories`)

Все эндпоинты требуют заголовок `X-User-Email`.

### GET `/categories`
Получение всех категорий пользователя

**Headers**:
- `X-User-Email`: `user@example.com`

**Response** — массив [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) (200 OK):
```json
[
  {
    "id": 1,
    "name": "Food",
    "userEmail": "user@example.com"
  }
]
```

---

### GET `/categories/{id}`
Получение категории по ID

**Path Parameters**:
- `id` — Long (идентификатор категории)

**Headers**:
- `X-User-Email`: `user@example.com`

**Response** — [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) (200 OK):
```json
{
  "id": 1,
  "name": "Food",
  "userEmail": "user@example.com"
}
```

**Ошибки**:
- `404` — категория не найдена или не принадлежит пользователю

---

### POST `/categories`
Создание новой категории

**Headers**:
- `X-User-Email`: `user@example.com`

**Request Body** — [`CategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/CategoryRequest.java):
```json
{
  "name": "Food"
}
```

**Response** — [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) (200 OK):
```json
{
  "id": 1,
  "name": "Food",
  "userEmail": "user@example.com"
}
```

**Ошибки**:
- `400` — валидация (пустое имя)
- `409` — категория с таким именем уже существует у пользователя

---

### PUT `/categories/{id}`
Обновление существующей категории

**Path Parameters**:
- `id` — Long (идентификатор категории)

**Headers**:
- `X-User-Email`: `user@example.com`

**Request Body** — [`CategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/CategoryRequest.java):
```json
{
  "name": "Updated Food"
}
```

**Response** — [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) (200 OK):
```json
{
  "id": 1,
  "name": "Updated Food",
  "userEmail": "user@example.com"
}
```

**Ошибки**:
- `400` — валидация
- `404` — категория не найдена
- `409` — категория с таким именем уже существует у пользователя

---

### DELETE `/categories/{id}`
Удаление категории по ID

**Path Parameters**:
- `id` — Long (идентификатор категории)

**Headers**:
- `X-User-Email`: `user@example.com`

**Response**: 200 OK (тело пустое)

**Ошибки**:
- `404` — категория не найдена
- `409` — категория используется в расходах (нельзя удалить)

---

## Модуль SubCategory (`/subcategories`)

Все эндпоинты требуют заголовок `X-User-Email`.

### GET `/subcategories`
Получение всех подкатегорий по ID категории

**Query Parameters**:
- `categoryId` — Long (идентификатор категории)

**Headers**:
- `X-User-Email`: `user@example.com`

**Response** — массив [`SubCategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryResponse.java) (200 OK):
```json
[
  {
    "id": 1,
    "name": "Restaurants",
    "categoryId": 1,
    "categoryName": "Food"
  }
]
```

---

### POST `/subcategories`
Создание новой подкатегории

**Headers**:
- `X-User-Email`: `user@example.com`

**Request Body** — [`SubCategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryRequest.java):
```json
{
  "name": "Restaurants",
  "categoryId": 1
}
```

**Response** — [`SubCategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryResponse.java) (200 OK):
```json
{
  "id": 1,
  "name": "Restaurants",
  "categoryId": 1,
  "categoryName": "Food"
}
```

**Ошибки**:
- `400` — валидация (пустое имя, отсутствует categoryId)
- `409` — подкатегория с таким именем уже существует у пользователя в данной категории

---

### PUT `/subcategories/{id}`
Обновление существующей подкатегории

**Path Parameters**:
- `id` — Long (идентификатор подкатегории)

**Headers**:
- `X-User-Email`: `user@example.com`

**Request Body** — [`SubCategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryRequest.java):
```json
{
  "name": "Updated Restaurants",
  "categoryId": 1
}
```

**Response** — [`SubCategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryResponse.java) (200 OK):
```json
{
  "id": 1,
  "name": "Updated Restaurants",
  "categoryId": 1,
  "categoryName": "Food"
}
```

**Ошибки**:
- `400` — валидация
- `404` — подкатегория не найдена
- `409` — подкатегория с таким именем уже существует у пользователя в данной категории

---

### DELETE `/subcategories/{id}`
Удаление подкатегории по ID

**Path Parameters**:
- `id` — Long (идентификатор подкатегории)

**Headers**:
- `X-User-Email`: `user@example.com`

**Response**: 200 OK (тело пустое)

**Ошибки**:
- `404` — подкатегория не найдена
- `409` — подкатегория используется в расходах (нельзя удалить)

---

## Модуль Spending (`/spending`)

Все эндпоинты требуют заголовок `X-User-Email`.

### GET `/spending`
Получение всех расходов пользователя

**Headers**:
- `X-User-Email`: `user@example.com`

**Response** — массив [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) (200 OK):
```json
[
  {
    "id": 1,
    "amount": "150.00",
    "categoryId": 1,
    "categoryName": "Food",
    "subcategoryId": 2,
    "subcategoryName": "Restaurants",
    "date": "2024-01-15",
    "description": "Lunch at restaurant",
    "userEmail": "user@example.com",
    "clientId": null
  }
]
```

---

### GET `/spending/{id}`
Получение расхода по ID

**Path Parameters**:
- `id` — Long (идентификатор расхода)

**Headers**:
- `X-User-Email`: `user@example.com`

**Response** — [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) (200 OK):
```json
{
  "id": 1,
  "amount": "150.00",
  "categoryId": 1,
  "categoryName": "Food",
  "subcategoryId": 2,
  "subcategoryName": "Restaurants",
  "date": "2024-01-15",
  "description": "Lunch at restaurant",
  "userEmail": "user@example.com"
}
```

**Ошибки**:
- `404` — расход не найден или не принадлежит пользователю

---

### POST `/spending`
Создание нового расхода

**Headers**:
- `X-User-Email`: `user@example.com`

**Request Body** — [`SpendingRequest`](../backend/src/main/java/spending/tracker/backend/dto/SpendingRequest.java):
```json
{
  "amount": 150.00,
  "categoryId": 1,
  "subcategoryId": 2,
  "description": "Lunch at restaurant",
  "date": "2025-02-03",
  "clientId": "3f1c9a7e-2b4d-4f1a-9c3e-7d2a1b0c4e5f"
}
```

**Примечания**:
- Поле `date` опционально: если не передано — устанавливается текущая дата сервера (онлайн-создание). Офлайн-клиент передаёт дату создания расхода.
- Поле `clientId` опционально: клиентский UUID для идемпотентности, не длиннее 64 символов (`@Size(max = 64)`, колонка `varchar(64)`). Повторный `POST` с тем же `clientId` того же пользователя не создаёт дубликат, а возвращает уже созданную запись (200 OK), в том числе при гонке двух одновременных запросов — второй ловит нарушение уникального индекса и возвращает запись первого.

**Response** — [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) (200 OK):
```json
{
  "id": 1,
  "amount": "150.00",
  "categoryId": 1,
  "categoryName": "Food",
  "subcategoryId": 2,
  "subcategoryName": "Restaurants",
  "date": "2025-02-03",
  "description": "Lunch at restaurant",
  "userEmail": "user@example.com",
  "clientId": "3f1c9a7e-2b4d-4f1a-9c3e-7d2a1b0c4e5f"
}
```

**Ошибки**:
- `400` — валидация (сумма не указана, категория не указана, `clientId` длиннее 64 символов)
- `404` — категория не найдена (`error = CATEGORY_NOT_FOUND`) или подкатегория не найдена (`error = RESOURCE_NOT_FOUND`)

---

### PUT `/spending/{id}`
Обновление существующего расхода

**Path Parameters**:
- `id` — Long (идентификатор расхода)

**Headers**:
- `X-User-Email`: `user@example.com`

**Request Body** — [`SpendingRequest`](../backend/src/main/java/spending/tracker/backend/dto/SpendingRequest.java):
```json
{
  "amount": 200.00,
  "categoryId": 1,
  "subcategoryId": 2,
  "date": "2024-01-15",
  "description": "Updated description"
}
```

> **Note**: Поле `date` является опциональным. Если передано — дата будет обновлена, иначе останется прежней.

**Response** — [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) (200 OK):
```json
{
  "id": 1,
  "amount": "200.00",
  "categoryId": 1,
  "categoryName": "Food",
  "subcategoryId": 2,
  "subcategoryName": "Restaurants",
  "date": "2024-01-15",
  "description": "Updated description",
  "userEmail": "user@example.com",
  "clientId": null
}
```

**Ошибки**:
- `400` — валидация
- `404` — расход не найден или не принадлежит пользователю (`error = RESOURCE_NOT_FOUND`), категория не найдена (`error = CATEGORY_NOT_FOUND`), подкатегория не найдена (`error = RESOURCE_NOT_FOUND`)

---

### DELETE `/spending/{id}`
Удаление расхода по ID

**Path Parameters**:
- `id` — Long (идентификатор расхода)

**Headers**:
- `X-User-Email`: `user@example.com`

**Response**: 200 OK (тело пустое)

**Ошибки**:
- `404` — расход не найден или не принадлежит пользователю

---

## Общие коды ошибок

Тело ошибки — [`ErrorResponse`](../backend/src/main/java/spending/tracker/backend/dto/ErrorResponse.java): поле `error` содержит структурированный код, `message` — человекочитаемое описание.

| Код | Описание |
|-----|----------|
| `400` | Bad Request — ошибки валидации входных данных |
| `404` | Not Found — ресурс не найден; `error = CATEGORY_NOT_FOUND` для отсутствующей категории расхода, `RESOURCE_NOT_FOUND` для остальных ресурсов |
| `409` | Conflict — дублирование имени или нарушение ограничений (категория используется) |

---

## Сводная таблица эндпоинтов

| Модуль | Метод | Эндпоинт | Описание | Request Body | Response |
|--------|-------|----------|----------|--------------|----------|
| User | POST | `/user` | Создать пользователя | [`UserRequest`](../backend/src/main/java/spending/tracker/backend/dto/UserRequest.java) | [`UserResponse`](../backend/src/main/java/spending/tracker/backend/dto/UserResponse.java) |
| User | GET | `/user` | Получить всех пользователей | — | [`UserResponse[]`](../backend/src/main/java/spending/tracker/backend/dto/UserResponse.java) |
| Category | GET | `/categories` | Получить категории пользователя | — | [`CategoryResponse[]`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) |
| Category | GET | `/categories/{id}` | Получить категорию по ID | — | [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) |
| Category | POST | `/categories` | Создать категорию | [`CategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/CategoryRequest.java) | [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) |
| Category | PUT | `/categories/{id}` | Обновить категорию | [`CategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/CategoryRequest.java) | [`CategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/CategoryResponse.java) |
| Category | DELETE | `/categories/{id}` | Удалить категорию | — | 200 OK |
| SubCategory | GET | `/subcategories?categoryId={id}` | Получить подкатегории категории | — | [`SubCategoryResponse[]`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryResponse.java) |
| SubCategory | POST | `/subcategories` | Создать подкатегорию | [`SubCategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryRequest.java) | [`SubCategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryResponse.java) |
| SubCategory | PUT | `/subcategories/{id}` | Обновить подкатегорию | [`SubCategoryRequest`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryRequest.java) | [`SubCategoryResponse`](../backend/src/main/java/spending/tracker/backend/dto/SubCategoryResponse.java) |
| SubCategory | DELETE | `/subcategories/{id}` | Удалить подкатегорию | — | 200 OK |
| Spending | GET | `/spending` | Получить расходы пользователя | — | [`SpendingResponse[]`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) |
| Spending | GET | `/spending/{id}` | Получить расход по ID | — | [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) |
| Spending | POST | `/spending` | Создать расход | [`SpendingRequest`](../backend/src/main/java/spending/tracker/backend/dto/SpendingRequest.java) | [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) |
| Spending | PUT | `/spending/{id}` | Обновить расход | [`SpendingRequest`](../backend/src/main/java/spending/tracker/backend/dto/SpendingRequest.java) | [`SpendingResponse`](../backend/src/main/java/spending/tracker/backend/dto/SpendingResponse.java) |
| Spending | DELETE | `/spending/{id}` | Удалить расход | — | 200 OK |