# UML Activity Diagram: `POST /api/v1/matches/submit`

Діаграма показує наскрізний сценарій фіксації результату матчу через п’ять
доріжок відповідальності: `Frontend SPA (Client)`, `match-analytics-service`,
`roster-service`, `rank-calculator-service` та `analytics_db`.

Вона відображає:

- перевірку JWT із відповідями `401 Unauthorized` і `403 Forbidden`;
- отримання ростеру та перевірку його стану: `ARCHIVED` → `409 Conflict`,
  `DRAFT` або відсутній ростер → `400 Bad Request`, `LOCKED` → продовження;
- внутрішній REST-виклик до `rank-calculator-service` для розрахунку RR;
- архівацію ростеру після успішного розрахунку;
- запис матчу в `analytics_db` і компенсаційний REST-виклик
  `POST /api/v1/rosters/{rosterId}/restore`, якщо збереження БД завершується
  помилкою (`500 Internal Server Error`).

## Експортована діаграма

![Діаграма діяльності](image-2.png)

## Код PlantUML

Повний вихідний код діаграми збережено у файлі
[`matches-submit-activity.puml`](matches-submit-activity.puml). Його можна
відкрити в PlantUML або іншому сумісному редакторі для повторного експорту.

```plantuml
@startuml

skinparam backgroundColor white
skinparam shadowing false
skinparam defaultFontName Arial
skinparam defaultFontSize 12
skinparam ArrowColor black
skinparam ArrowThickness 1
skinparam roundcorner 8
skinparam nodesep 12
skinparam ranksep 15

skinparam activity {
    BackgroundColor white
    BorderColor black
    FontColor black
    FontSize 12
    DiamondBackgroundColor white
    DiamondBorderColor black
    DiamondFontSize 11
    StartColor black
    EndColor black
}

skinparam swimlane {
    BorderColor #888888
    BorderThickness 1
    TitleBackgroundColor #EEEEEE
    TitleFontColor black
    TitleFontSize 13
    TitleFontStyle bold
}

|Frontend SPA|
|match-analytics-service|
|roster-service|
|rank-calculator-service|
|analytics_db|

|Frontend SPA|
start
:POST /api/v1/matches/submit;

|match-analytics-service|
:Перевірити JWT-токен;

if (JWT валідний?) then (так)
else (ні)
    if (Токен відсутній або\nпрострочений?) then (так)
        :401 Unauthorized;
        stop
    else (ні)
        :403 Forbidden;
        stop
    endif
endif

:GET /api/v1/rosters/\n{rosterId};

|roster-service|
:Знайти ростер;

if (Ростер існує?) then (так)
else (ні)
    :400 Bad Request;
    stop
endif

:Перевірити статус ростеру;

if (Статус ARCHIVED?) then (так)
    :409 Conflict;
    stop
elseif (Статус DRAFT?) then (так)
    :400 Bad Request;
    stop
else (LOCKED)
    :Повернути дані ростеру;
endif

|match-analytics-service|
:Отримати дані ростеру;
:Підготувати дані для\nрозрахунку рейтингу;
:POST /internal/v1/\ncalculate-rating;

|rank-calculator-service|
:Розрахувати RR delta;
:Визначити tierStatus;
:Повернути результат;

|match-analytics-service|
:Отримати RR delta\nі tierStatus;
:POST /api/v1/rosters/\n{rosterId}/archive;

|roster-service|
:Перевести статус\nLOCKED → ARCHIVED;
:Підтвердити архівацію;

|match-analytics-service|
:Зберегти матч\nі статистику гравців;

|analytics_db|
:Виконати INSERT;

if (Збереження успішне?) then (так)

    :COMMIT;

    |match-analytics-service|
    :Сформувати\nMatchSubmissionResponse;
    :Повернути успішну відповідь;

    |Frontend SPA|
    :Показати результат;
    stop

else (ні)

    :ROLLBACK;

    |match-analytics-service|
    :POST /api/v1/rosters/\n{rosterId}/restore;

    |roster-service|
    :Виконати компенсаційний відкат;
    :Перевести статус\nARCHIVED → LOCKED;
    :Підтвердити відкат;

    |match-analytics-service|
    :500 Internal Server Error;

    |Frontend SPA|
    :Показати повідомлення\nпро помилку;
    stop

endif

@enduml
```

Це валідний PlantUML-код підключення повної діаграми. Саме джерело
`matches-submit-activity.puml` лежить поруч, тому його можна редагувати й
повторно експортувати без дублювання коду в документації.

Перевірка проєкту: `./gradlew test`
