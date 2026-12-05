# サービスデスク (`servicedesk`)

お客様やエージェントが出した依頼と、その対応の記録。バックエンドの `servicedesk` グループの機能 (request、task、stafffield、triage、slametric など) が持つ。

前半の主題領域の節が論理設計 (実体・属性・関連) で、後半の「物理設計」の節が表・列・制約・索引。サービスデスク全体の方針とドメインの一覧は [DB の設計書](README.md) にある。

## 依頼

依頼と、その履歴・コメント・添付・関係者・ラベル・関連・元の番号。

```mermaid
erDiagram
    service_requests["依頼"]
    request_activity["依頼の履歴"]
    activity_mentions["メンション"]
    attachments["添付ファイル"]
    request_participants["依頼の関係者"]
    request_labels["依頼のラベル"]
    request_links["依頼の関連"]
    request_key_aliases["依頼の元の番号"]
    users["利用者 [platform]"]
    services["サービス [platform]"]
    contracts["契約 [configuration]"]
    service_plans["プラン [configuration]"]
    request_types["依頼タイプ [platform]"]
    customer_companies["顧客企業 [platform]"]
    organizations["組織 [platform]"]
    workflow_statuses["ステータス [platform]"]
    teams["チーム [platform]"]
    request_activity ||--o{ activity_mentions : "コメント"
    users ||--o{ activity_mentions : "利用者"
    request_activity |o--o{ attachments : "コメント"
    service_requests |o--o{ attachments : "依頼"
    users ||--o{ attachments : "アップロードした人"
    users |o--o{ request_activity : "操作した人"
    users |o--o{ request_activity : "変更前の利用者"
    service_requests ||--o{ request_activity : "依頼"
    users |o--o{ request_activity : "変更後の利用者"
    service_requests ||--o{ request_key_aliases : "依頼"
    services ||--o{ request_key_aliases : "サービス"
    service_requests ||--o{ request_labels : "依頼"
    service_requests ||--o{ request_links : "関連元の依頼"
    service_requests ||--o{ request_links : "関連先の依頼"
    service_requests ||--o{ request_participants : "依頼"
    users ||--o{ request_participants : "関係者"
    users |o--o{ service_requests : "担当者"
    contracts |o--o{ service_requests : "適用した契約"
    service_plans |o--o{ service_requests : "SLA のプラン"
    service_requests |o--o{ service_requests : "原因の問題"
    users ||--o{ service_requests : "報告者"
    request_types |o--o{ service_requests : "依頼タイプ"
    services ||--o{ service_requests : "サービス"
    customer_companies |o--o{ service_requests : "共有先の顧客企業"
    organizations |o--o{ service_requests : "共有先の組織"
    workflow_statuses ||--o{ service_requests : "ステータス"
    teams |o--o{ service_requests : "担当チーム"
```

### 依頼 (`service_requests`)

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 ID | `id` | |
| サービス | `service_id` | |
| 番号 | `number` | サービスの中で一意の連番。キーと合わせて `SD-12` のように見せる |
| 依頼タイプ | `request_type_id` | 依頼タイプを消すと空になる |
| 依頼タイプ名 | `request_type_name` | 依頼を作ったときの依頼タイプの名前。依頼タイプを消しても残る |
| 要約 | `summary` | |
| 詳細 | `details` | |
| 回答 | `answers` | 依頼タイプのフィールドへの回答 (ラベルと値の組の配列) |
| 報告者 | `reporter_id` | 依頼を出したお客様。代理で作ったときも、お客様を報告者にする |
| 作成日時 | `created_at` | |
| 優先度 | `priority` | `HIGHEST`・`HIGH`・`MEDIUM`・`LOW`・`LOWEST` |
| 担当者 | `assignee_id` | 空なら未割り当て |
| 更新日時 | `updated_at` | |
| 共有先の組織 | `shared_with` | この組織のメンバーにも依頼を見せる。組織を消すと空になる |
| 共有先の顧客企業 | `shared_with_company` | この顧客企業のすべての組織のメンバーにも依頼を見せる。共有先の組織とどちらか一方だけ。企業を消すと空になる |
| ステータス | `status_id` | 同じサービスのステータス |
| 作業の分類 | `work_category` | 依頼を作ったときの依頼タイプの分類 |
| 原因の問題 | `problem_id` | インシデントだけが持つ、原因として結び付けた問題の依頼 |
| 変更のリスク | `change_risk` | 変更だけが持つ。`LOW`・`MEDIUM`・`HIGH` |
| 変更の開始予定 | `planned_start` | リスクと開始・終了予定は組で持つ |
| 変更の終了予定 | `planned_end` | 開始予定より後 |
| 担当チーム | `team_id` | チームを消すと空になる |
| SLA のプラン | `plan_id` | 依頼を作ったときに、報告者に効いていた契約のうち、いちばん上位のプラン。あとで契約を変えても変わらない。プランを消すと空になる |
| 適用した契約 | `contract_id` | 依頼を作ったときに、報告者に効いていた契約のうち、いちばん上位のプランの契約。このアプリのサービスへの依頼や、契約が無ければ空。契約を消すと空になる |

### 依頼の履歴 (`request_activity`)

依頼に起きたこと (ステータス・担当者・優先度などの変更、コメント、承認の決定) を時刻順に記録する。操作した人か、自動化のルールのどちらか一方を必ず持つ。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 履歴 ID | `id` | |
| 依頼 | `request_id` | |
| 操作した人 | `actor_id` | 自動化のルールが操作したときは空 |
| 種類 | `kind` | `STATUS_CHANGED`・`ASSIGNEE_CHANGED`・`PRIORITY_CHANGED`・`COMMENTED`・`APPROVAL_DECIDED`・`PROBLEM_LINKED`・`CHANGE_PLANNED`・`LABELS_CHANGED`・`TEAM_CHANGED`・`MOVED` |
| 変更前の値 | `from_value` | 優先度やラベルなど、値で表せる変更の前の値。ほかのサービスへ移したときは元の番号 |
| 変更後の値 | `to_value` | 承認の決定では `APPROVED` か `DECLINED`、変更の計画ではリスク |
| 本文 | `body` | コメントだけが持つ。削除したコメントは空文字 |
| 社内メモ | `internal` | エージェントだけが見るコメント。コメントだけが真になれる |
| 日時 | `created_at` | |
| 変更前の利用者 | `from_user_id` | 担当者の変更の前の担当者 |
| 変更後の利用者 | `to_user_id` | 担当者の変更の後の担当者 |
| 変更前の名前 | `from_name` | ステータスやチームの変更の前の名前と、移す前のサービスの名前。名前を変えても記録は変わらない |
| 変更後の名前 | `to_name` | |
| 自動化のルール名 | `rule_name` | 自動化のルールが操作したときのルールの名前 |
| 編集日時 | `edited_at` | コメントを編集した日時 |
| 削除済み | `deleted` | コメントを削除したか |

### メンション (`activity_mentions`)

コメントの中で `@` で名前を挙げた利用者。挙げられた人に通知する。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| コメント | `activity_id` | |
| 利用者 | `user_id` | |

### 添付ファイル (`attachments`)

依頼かコメントに付けたファイル。アップロードした直後はどちらにも結び付かず、依頼やコメントを保存したときに結び付く。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 添付ファイル ID | `id` | アプリが採番する |
| アップロードした人 | `uploader_id` | |
| コメント | `activity_id` | コメントに付けたとき |
| ファイル名 | `file_name` | |
| 種類 | `content_type` | MIME タイプ |
| 大きさ | `size_bytes` | バイト数。内容の長さと一致する |
| 内容 | `content` | |
| アップロード日時 | `uploaded_at` | |
| 依頼 | `request_id` | 依頼を出すときに付けたとき。コメントと同時には持たない |

### 依頼の関係者 (`request_participants`)

報告者のほかに依頼を見て返信できるお客様。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 | `request_id` | |
| 関係者 | `user_id` | |
| 追加日時 | `added_at` | |

### 依頼のラベル (`request_labels`)

エージェントが依頼に付ける自由な分類。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 | `request_id` | |
| ラベル | `label` | 空白を含まない 50 文字までの文字列 |

### 依頼の関連 (`request_links`)

2 つの依頼の関係。向きを持つ。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 関連 ID | `id` | |
| 関連元の依頼 | `from_id` | |
| 関連先の依頼 | `to_id` | 関連元と異なる。同じ組は 1 度だけ |
| 種類 | `kind` | `RELATES` (関連する)・`DUPLICATES` (重複する)・`BLOCKS` (妨げる) |
| 作成日時 | `created_at` | |

### 依頼の元の番号 (`request_key_aliases`)

ほかのサービスへ移した依頼の、移す前の番号 (サービスと連番)。元の番号で開いた画面や、元の番号への返信のメールを、移した先の依頼に届ける。番号は使い回さない。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| サービス | `service_id` | 移す前のサービス |
| 連番 | `number` | 移す前の連番。正の数 |
| 依頼 | `request_id` | 今の依頼。依頼を消すと一緒に消える |

## 承認

承認が必要なステータスに入った依頼の、承認の進み具合。承認者が承認か却下を決めると次のステータスへ進む。

```mermaid
erDiagram
    request_approvals["依頼の承認"]
    request_approval_approvers["依頼の承認者"]
    users["利用者 [platform]"]
    workflow_statuses["ステータス [platform]"]
    service_requests["依頼"]
    request_approvals ||--o{ request_approval_approvers : "承認"
    users ||--o{ request_approval_approvers : "承認者"
    workflow_statuses ||--o{ request_approvals : "承認したときのステータス"
    workflow_statuses ||--o{ request_approvals : "却下したときのステータス"
    service_requests ||--o| request_approvals : "依頼"
    workflow_statuses ||--o{ request_approvals : "承認を待つステータス"
```

### 依頼の承認 (`request_approvals`)

依頼が承認の必要なステータスに入ったときに作る、決定待ちの承認。依頼ごとに 1 件まで。必要な数だけ承認されるか、誰か 1 人が却下すると消え、結果は依頼の履歴に残る。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 承認 ID | `id` | |
| 依頼 | `request_id` | 一意 |
| 承認を待つステータス | `status_id` | |
| 承認したときのステータス | `approved_status_id` | 承認を作ったときのワークフローの設定を写す |
| 却下したときのステータス | `declined_status_id` | |
| 必要な承認の数 | `approvals_needed` | 承認を作ったときのワークフローの設定を写す |
| 作成日時 | `created_at` | |

### 依頼の承認者 (`request_approval_approvers`)

その承認を決められる利用者。承認を作ったときのステータスの承認者を写す。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 承認 | `approval_id` | |
| 承認者 | `user_id` | |
| 承認日時 | `approved_at` | この承認者が承認した日時。まだなら空 |

## エージェント用フィールドとタスク

エージェントだけが見る項目、依頼タイプごとのタスクのひな形と依頼のタスク、影響度と緊急度。

```mermaid
erDiagram
    staff_fields["エージェント用フィールド"]
    staff_field_values["エージェント用フィールドの値"]
    request_type_tasks["依頼タイプのタスクのひな形"]
    request_tasks["依頼のタスク"]
    request_assessments["依頼の影響度と緊急度"]
    service_requests["依頼"]
    users["利用者 [platform]"]
    teams["チーム [platform]"]
    request_types["依頼タイプ [platform]"]
    services["サービス [platform]"]
    service_requests ||--o| request_assessments : "依頼"
    users |o--o{ request_tasks : "担当者"
    users |o--o{ request_tasks : "作った人"
    service_requests ||--o{ request_tasks : "依頼"
    teams |o--o{ request_tasks : "チーム"
    request_types ||--o{ request_type_tasks : "依頼タイプ"
    teams |o--o{ request_type_tasks : "チーム"
    staff_fields ||--o{ staff_field_values : "フィールド"
    service_requests ||--o{ staff_field_values : "依頼"
    services ||--o{ staff_fields : "サービス"
```

### エージェント用フィールド (`staff_fields`)

エージェントだけが見て入力する、サービスごとの項目。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| フィールド ID | `id` | |
| サービス | `service_id` | |
| ラベル | `label` | サービスの中で一意 |
| 種類 | `kind` | 依頼タイプのフィールドと同じ種類 |
| 選択肢 | `options` | |
| 表示順 | `position` | |

### エージェント用フィールドの値 (`staff_field_values`)

依頼ごとのエージェント用フィールドの値。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 | `request_id` | |
| フィールド | `field_id` | |
| 値 | `value` | フィールドの種類に応じた文字列 |

### 依頼タイプのタスクのひな形 (`request_type_tasks`)

依頼タイプの依頼が作られたときに、自動で作る依頼のタスク。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| ひな形 ID | `id` | |
| 依頼タイプ | `request_type_id` | 依頼タイプを消すと一緒に消える |
| 表示順 | `position` | 依頼タイプの中で一意。この順にタスクを作る |
| タイトル | `title` | 200 文字まで |
| チーム | `team_id` | 依頼タイプと同じサービスのチーム。チームを消すと空になる |

### 依頼のタスク (`request_tasks`)

1 件の依頼の作業を分けたもの (サブタスク)。チームと担当者に任せ、状態を進める。スタッフだけが見る。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| タスク ID | `id` | |
| 依頼 | `request_id` | |
| タイトル | `title` | 200 文字まで |
| チーム | `team_id` | 依頼と同じサービスのチーム。チームを消すと空になる |
| 担当者 | `assignee_id` | 依頼を扱えるエージェントか管理者 |
| 状態 | `status` | 未着手 (`TODO`)・作業中 (`IN_PROGRESS`)・完了 (`DONE`) |
| 作った人 | `created_by` | タスクのひな形から作ったタスクは空 |
| 作成日時 | `created_at` | |
| 完了日時 | `completed_at` | 完了にした日時。完了でなければ空 |

### 依頼の影響度と緊急度 (`request_assessments`)

エージェントが依頼に付けた影響度と緊急度。依頼ごとに 1 件。組から依頼の優先度を決める。スタッフだけが見る。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 | `request_id` | |
| 影響度 | `impact` | 高 (`HIGH`)・中 (`MEDIUM`)・低 (`LOW`) |
| 緊急度 | `urgency` | 高 (`HIGH`)・中 (`MEDIUM`)・低 (`LOW`) |

## SLA

SLA の目標は、サービスの既定・依頼タイプごと・サービスのプランごと・独自の指標で持つ。依頼にはプラン > 依頼タイプ > サービスの順に、指標と優先度の組ごとに効く。時間は [基盤](platform.md) の営業時間だけを数える。ただし、24 時間 365 日で測るプランの依頼は、すべての時間を数える。

```mermaid
erDiagram
    service_sla_goals["サービスの SLA 目標"]
    request_type_sla_goals["依頼タイプの SLA 目標"]
    plan_sla_calendars["プランの SLA を測る時間"]
    plan_sla_goals["プランの SLA 目標"]
    plan_sla_metric_goals["プランの独自の指標の目標"]
    sla_metrics["SLA の指標"]
    sla_metric_goals["SLA の指標の目標"]
    service_plans["プラン [configuration]"]
    request_types["依頼タイプ [platform]"]
    services["サービス [platform]"]
    service_plans ||--o| plan_sla_calendars : "プラン"
    service_plans ||--o{ plan_sla_goals : "プラン"
    service_plans ||--o{ plan_sla_metric_goals : "プラン"
    request_types ||--o{ request_type_sla_goals : "依頼タイプ"
    services ||--o{ service_sla_goals : "サービス"
    sla_metrics ||--o{ sla_metric_goals : "指標"
    services ||--o{ sla_metrics : "サービス"
```

### サービスの SLA 目標 (`service_sla_goals`)

初回応答と解決までの時間の、優先度ごとの既定の目標。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| サービス | `service_id` | |
| 指標 | `metric` | `FIRST_RESPONSE` (初回応答) か `RESOLUTION` (解決) |
| 優先度 | `priority` | |
| 目標の分 | `target_minutes` | 営業時間で数える。1 から 60000 |

### 依頼タイプの SLA 目標 (`request_type_sla_goals`)

依頼タイプごとに、サービスの既定を上書きする目標。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼タイプ | `request_type_id` | |
| 指標 | `metric` | |
| 優先度 | `priority` | |
| 目標の分 | `target_minutes` | |

### プランの SLA を測る時間 (`plan_sla_calendars`)

サービスのプランの依頼を、どの時間で測るか。行が無いプランは、サービスの営業時間で測る。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| プラン | `plan_id` | プランを消すと消える |
| 24 時間 365 日 | `around_the_clock` | 真なら、営業時間と休日を無視してすべての時間を数える |

### プランの SLA 目標 (`plan_sla_goals`)

サービスのプランごとに、依頼タイプとサービスの目標を上書きする目標。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| プラン | `plan_id` | プランを消すと消える |
| 指標 | `metric` | `FIRST_RESPONSE` か `RESOLUTION` |
| 優先度 | `priority` | |
| 目標の分 | `target_minutes` | 1 から 60000 |

### プランの独自の指標の目標 (`plan_sla_metric_goals`)

サービスのプランごとに、独自の SLA の指標の目標を上書きする。指標は名前で指す (指標を保存し直すと ID が変わるため)。名前の指標がサービスに無ければ効かない。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| プラン | `plan_id` | プランを消すと消える |
| 指標の名前 | `metric_name` | |
| 優先度 | `priority` | |
| 目標の分 | `target_minutes` | 1 から 60000 |

### SLA の指標 (`sla_metrics`)

管理者が定義する独自の SLA。いつ数え始め、いつ止め、どのステータス分類の間は止めておくかを決める。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 指標 ID | `id` | |
| サービス | `service_id` | |
| 名前 | `name` | サービスの中で一意 |
| 開始の条件 | `starts_on` | `REQUEST_CREATED` (依頼の作成) か `WORK_STARTED` (対応の開始) |
| 停止の条件 | `stops_on` | `FIRST_REPLY` (最初の返信)・`WORK_STARTED`・`RESOLVED` (解決) |
| 一時停止するステータス分類 | `paused_in` | この分類のステータスにいる間は数えない |
| 表示順 | `position` | |

### SLA の指標の目標 (`sla_metric_goals`)

独自の SLA の、優先度ごとの目標。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 指標 | `metric_id` | |
| 優先度 | `priority` | |
| 目標の分 | `target_minutes` | |

## 依頼とほかの情報の結び付き

依頼に結び付けた資産、依頼から作った記事、依頼を受け付けたサービス。結び付きは依頼の側が持つ。

```mermaid
erDiagram
    request_assets["依頼の資産"]
    request_articles["依頼から作った記事"]
    articles["記事 [selfservice]"]
    service_requests["依頼"]
    assets["資産 [configuration]"]
    articles ||--o| request_articles : "記事"
    service_requests ||--o{ request_articles : "依頼"
    assets ||--o{ request_assets : "資産"
    service_requests ||--o{ request_assets : "依頼"
```

### 依頼の資産 (`request_assets`)

依頼と資産の多対多の関連。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 | `request_id` | |
| 資産 | `asset_id` | |

### 依頼から作った記事 (`request_articles`)

解決した依頼から作った記事と、元の依頼の結び付き。記事ごとに 1 件。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 記事 | `article_id` | |
| 依頼 | `request_id` | 1 件の依頼から 10 件まで |

## 対応の支援

エージェントの返信の定型文、キューの保存フィルター、お客様の満足度の評価。

```mermaid
erDiagram
    reply_templates["返信の定型文"]
    saved_queue_filters["保存フィルター"]
    satisfaction_ratings["満足度の評価"]
    services["サービス [platform]"]
    service_requests["依頼"]
    users["利用者 [platform]"]
    services ||--o{ reply_templates : "サービス"
    service_requests ||--o| satisfaction_ratings : "依頼"
    users ||--o{ saved_queue_filters : "持ち主"
```

### 返信の定型文 (`reply_templates`)

エージェントがコメントに差し込む定型文。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 定型文 ID | `id` | |
| サービス | `service_id` | |
| 名前 | `name` | サービスの中で一意 |
| 本文 | `body` | |

### 保存フィルター (`saved_queue_filters`)

エージェントがキューの絞り込み条件に名前を付けて保存したもの。共有すると、ほかのエージェントも使える。配列の条件は、空なら絞り込まない。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| フィルター ID | `id` | |
| 持ち主 | `owner_id` | |
| 名前 | `name` | 持ち主の中で一意 |
| 共有 | `shared` | |
| サービスのキー | `service_keys` | |
| 依頼タイプ | `request_type_ids` | |
| ステータス分類 | `statuses` | |
| 優先度 | `priorities` | |
| 自分が担当 | `assignee_me` | |
| 未割り当て | `assignee_unassigned` | |
| 担当者 | `assignee_ids` | |
| SLA | `sla` | `ANY` (問わない)・`AT_RISK` (期限が近い)・`BREACHED` (超過) |
| 作業の分類 | `work_categories` | |
| 検索文字列 | `search_text` | 要約や詳細に含む文字列 |
| ラベル | `labels` | |
| 報告者の文字列 | `reporter_text` | 報告者の名前・メールアドレス・組織の名前に含む文字列 |
| 作成からの日数 | `created_within_days` | この日数の間に作った依頼 (1 から 365) |
| 更新のない日数 | `not_updated_for_days` | この日数より長く更新のない依頼 (1 から 365) |
| 並び順 | `queue_order` | `RECENTLY_UPDATED`・`LEAST_RECENTLY_UPDATED`・`NEWEST`・`OLDEST`・`PRIORITY`・`ORGANIZATION` (報告者の組織の名前順) |
| チーム | `team_ids` | |
| 報告者の組織 | `organization_ids` | 報告者がどれかに入っている組織 |
| プラン | `plan_ids` | 依頼に効いた SLA のプランのどれか |

### 満足度の評価 (`satisfaction_ratings`)

解決した依頼にお客様が付ける評価。依頼ごとに 1 件。

| 属性 | 列 | 説明 |
| --- | --- | --- |
| 依頼 | `request_id` | |
| 評価 | `rating` | 1 から 5 |
| コメント | `comment` | |
| 評価日時 | `rated_at` | |

## 物理設計

この節は `node scripts/check-db-docs.mjs --write` が、Flyway のマイグレーションを使い捨ての PostgreSQL に適用し、そのカタログから生成する。手で編集しない。表と列の論理名は前半の論理設計から取る。CI はマイグレーションとこの節が食い違うと失敗する。ほかのドメインの表への参照には `[ドメイン]` を付ける。DBMS とすべての表の一覧は [DB の設計書](README.md) にある。

### 表の一覧

| 表 | 論理名 | 主題領域 | 作成したマイグレーション |
| --- | --- | --- | --- |
| [`service_requests`](#service_requests) | 依頼 | 依頼 | `V4__create_service_requests.sql` |
| [`request_activity`](#request_activity) | 依頼の履歴 | 依頼 | `V5__add_request_handling.sql` |
| [`activity_mentions`](#activity_mentions) | メンション | 依頼 | `V44__create_activity_mentions.sql` |
| [`attachments`](#attachments) | 添付ファイル | 依頼 | `V35__create_attachments.sql` |
| [`request_participants`](#request_participants) | 依頼の関係者 | 依頼 | `V24__create_request_participants.sql` |
| [`request_labels`](#request_labels) | 依頼のラベル | 依頼 | `V41__create_request_labels.sql` |
| [`request_links`](#request_links) | 依頼の関連 | 依頼 | `V25__create_request_links.sql` |
| [`request_key_aliases`](#request_key_aliases) | 依頼の元の番号 | 依頼 | `V109__create_request_key_aliases.sql` |
| [`request_approvals`](#request_approvals) | 依頼の承認 | 承認 | `V13__create_approvals.sql` |
| [`request_approval_approvers`](#request_approval_approvers) | 依頼の承認者 | 承認 | `V13__create_approvals.sql` |
| [`staff_fields`](#staff_fields) | エージェント用フィールド | エージェント用フィールドとタスク | `V50__create_staff_fields.sql` |
| [`staff_field_values`](#staff_field_values) | エージェント用フィールドの値 | エージェント用フィールドとタスク | `V50__create_staff_fields.sql` |
| [`request_type_tasks`](#request_type_tasks) | 依頼タイプのタスクのひな形 | エージェント用フィールドとタスク | `V80__add_task_templates.sql` |
| [`request_tasks`](#request_tasks) | 依頼のタスク | エージェント用フィールドとタスク | `V79__create_request_tasks.sql` |
| [`request_assessments`](#request_assessments) | 依頼の影響度と緊急度 | エージェント用フィールドとタスク | `V83__create_request_assessments.sql` |
| [`service_sla_goals`](#service_sla_goals) | サービスの SLA 目標 | SLA | `V105__rename_support_desks_to_services.sql` |
| [`request_type_sla_goals`](#request_type_sla_goals) | 依頼タイプの SLA 目標 | SLA | `V60__create_request_type_sla_goals.sql` |
| [`plan_sla_calendars`](#plan_sla_calendars) | プランの SLA を測る時間 | SLA | `V96__apply_plan_service_levels.sql` |
| [`plan_sla_goals`](#plan_sla_goals) | プランの SLA 目標 | SLA | `V96__apply_plan_service_levels.sql` |
| [`plan_sla_metric_goals`](#plan_sla_metric_goals) | プランの独自の指標の目標 | SLA | `V96__apply_plan_service_levels.sql` |
| [`sla_metrics`](#sla_metrics) | SLA の指標 | SLA | `V61__create_sla_metrics.sql` |
| [`sla_metric_goals`](#sla_metric_goals) | SLA の指標の目標 | SLA | `V61__create_sla_metrics.sql` |
| [`request_assets`](#request_assets) | 依頼の資産 | 依頼とほかの情報の結び付き | `V20__create_assets.sql` |
| [`request_articles`](#request_articles) | 依頼から作った記事 | 依頼とほかの情報の結び付き | `V85__create_request_articles.sql` |
| [`reply_templates`](#reply_templates) | 返信の定型文 | 対応の支援 | `V43__create_reply_templates.sql` |
| [`saved_queue_filters`](#saved_queue_filters) | 保存フィルター | 対応の支援 | `V10__create_saved_queue_filters.sql` |
| [`satisfaction_ratings`](#satisfaction_ratings) | 満足度の評価 | 対応の支援 | `V22__create_satisfaction_ratings.sql` |

### 依頼 の表

#### service_requests

論理名: 依頼 / 主題領域: 依頼 / 作成したマイグレーション: `V4__create_service_requests.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 依頼 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `service_id` | サービス | `uuid` | NOT NULL |  | FK |
| 3 | `number` | 番号 | `integer` | NOT NULL |  |  |
| 4 | `request_type_id` | 依頼タイプ | `uuid` | NULL |  | FK |
| 5 | `request_type_name` | 依頼タイプ名 | `text` | NOT NULL |  |  |
| 6 | `summary` | 要約 | `text` | NOT NULL |  |  |
| 7 | `details` | 詳細 | `text` | NOT NULL | `''::text` |  |
| 8 | `answers` | 回答 | `jsonb` | NOT NULL | `'[]'::jsonb` |  |
| 9 | `reporter_id` | 報告者 | `uuid` | NOT NULL |  | FK |
| 10 | `created_at` | 作成日時 | `timestamp with time zone` | NOT NULL | `now()` |  |
| 11 | `priority` | 優先度 | `text` | NOT NULL | `'MEDIUM'::text` |  |
| 12 | `assignee_id` | 担当者 | `uuid` | NULL |  | FK |
| 13 | `updated_at` | 更新日時 | `timestamp with time zone` | NOT NULL | `now()` |  |
| 14 | `shared_with` | 共有先の組織 | `uuid` | NULL |  | FK |
| 15 | `status_id` | ステータス | `uuid` | NOT NULL |  | FK |
| 16 | `work_category` | 作業の分類 | `text` | NOT NULL | `'SERVICE_REQUEST'::text` |  |
| 17 | `problem_id` | 原因の問題 | `uuid` | NULL |  | FK |
| 18 | `change_risk` | 変更のリスク | `text` | NULL |  |  |
| 19 | `planned_start` | 変更の開始予定 | `timestamp with time zone` | NULL |  |  |
| 20 | `planned_end` | 変更の終了予定 | `timestamp with time zone` | NULL |  |  |
| 21 | `team_id` | 担当チーム | `uuid` | NULL |  | FK |
| 22 | `shared_with_company` | 共有先の顧客企業 | `uuid` | NULL |  | FK |
| 23 | `plan_id` | SLA のプラン | `uuid` | NULL |  | FK |
| 24 | `contract_id` | 適用した契約 | `uuid` | NULL |  | FK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `service_requests_answers_is_array` | 検査 |  | `CHECK ((jsonb_typeof(answers) = 'array'::text))` |
| `service_requests_change_ends_after_it_starts` | 検査 |  | `CHECK ((planned_end > planned_start))` |
| `service_requests_change_plan_is_whole` | 検査 |  | `CHECK ((((change_risk IS NULL) = (planned_start IS NULL)) AND ((planned_start IS NULL) = (planned_end IS NULL))))` |
| `service_requests_change_risk_is_known` | 検査 |  | `CHECK ((change_risk = ANY (ARRAY['LOW'::text, 'MEDIUM'::text, 'HIGH'::text])))` |
| `service_requests_number_is_positive` | 検査 |  | `CHECK ((number > 0))` |
| `service_requests_only_changes_are_planned` | 検査 |  | `CHECK (((change_risk IS NULL) OR (work_category = 'CHANGE'::text)))` |
| `service_requests_only_incidents_have_a_problem` | 検査 |  | `CHECK (((problem_id IS NULL) OR ((work_category = 'INCIDENT'::text) AND (problem_id <> id))))` |
| `service_requests_priority_is_known` | 検査 |  | `CHECK ((priority = ANY (ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text])))` |
| `service_requests_shared_with_one` | 検査 |  | `CHECK ((num_nonnulls(shared_with, shared_with_company) <= 1))` |
| `service_requests_work_category_is_known` | 検査 |  | `CHECK ((work_category = ANY (ARRAY['SERVICE_REQUEST'::text, 'INCIDENT'::text, 'PROBLEM'::text, 'CHANGE'::text])))` |
| `service_requests_assignee_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (assignee_id) REFERENCES users(id)` |
| `service_requests_contract_id_fkey` | 外部キー | [`contracts`](configuration.md#contracts) [configuration] | `FOREIGN KEY (contract_id) REFERENCES contracts(id) ON DELETE SET NULL` |
| `service_requests_plan_id_fkey` | 外部キー | [`service_plans`](configuration.md#service_plans) [configuration] | `FOREIGN KEY (plan_id) REFERENCES service_plans(id) ON DELETE SET NULL` |
| `service_requests_problem_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (problem_id) REFERENCES service_requests(id) ON DELETE SET NULL (problem_id)` |
| `service_requests_reporter_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (reporter_id) REFERENCES users(id)` |
| `service_requests_request_type_in_same_service` | 外部キー | [`request_types`](platform.md#request_types) [platform] | `FOREIGN KEY (request_type_id, service_id) REFERENCES request_types(id, service_id) ON DELETE SET NULL (request_type_id)` |
| `service_requests_service_id_fkey` | 外部キー | [`services`](platform.md#services) [platform] | `FOREIGN KEY (service_id) REFERENCES services(id)` |
| `service_requests_shared_with_company_fkey` | 外部キー | [`customer_companies`](platform.md#customer_companies) [platform] | `FOREIGN KEY (shared_with_company) REFERENCES customer_companies(id) ON DELETE SET NULL` |
| `service_requests_shared_with_fkey` | 外部キー | [`organizations`](platform.md#organizations) [platform] | `FOREIGN KEY (shared_with) REFERENCES organizations(id) ON DELETE SET NULL (shared_with)` |
| `service_requests_status_in_same_service` | 外部キー | [`workflow_statuses`](platform.md#workflow_statuses) [platform] | `FOREIGN KEY (status_id, service_id) REFERENCES workflow_statuses(id, service_id)` |
| `service_requests_team_id_fkey` | 外部キー | [`teams`](platform.md#teams) [platform] | `FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE SET NULL (team_id)` |
| `service_requests_pkey` | 主キー |  | `PRIMARY KEY (id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `service_requests_assignee` |  |  | `btree (assignee_id, updated_at DESC)` |
| `service_requests_contract` |  |  | `btree (contract_id)` |
| `service_requests_pkey` | 一意 | 制約 | `btree (id)` |
| `service_requests_plan` |  |  | `btree (plan_id)` |
| `service_requests_planned_start` |  |  | `btree (planned_start) WHERE (planned_start IS NOT NULL)` |
| `service_requests_problem_id_idx` |  |  | `btree (problem_id)` |
| `service_requests_reporter` |  |  | `btree (reporter_id, created_at DESC)` |
| `service_requests_request_type_in_same_service_idx` |  |  | `btree (request_type_id, service_id)` |
| `service_requests_service_number_key` | 一意 |  | `btree (service_id, number)` |
| `service_requests_shared_with` |  |  | `btree (shared_with, updated_at DESC)` |
| `service_requests_shared_with_company` |  |  | `btree (shared_with_company)` |
| `service_requests_status` |  |  | `btree (status_id, service_id, updated_at DESC)` |
| `service_requests_team_id_idx` |  |  | `btree (team_id)` |

#### request_activity

論理名: 依頼の履歴 / 主題領域: 依頼 / 作成したマイグレーション: `V5__add_request_handling.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 履歴 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK |
| 3 | `actor_id` | 操作した人 | `uuid` | NULL |  | FK |
| 4 | `kind` | 種類 | `text` | NOT NULL |  |  |
| 5 | `from_value` | 変更前の値 | `text` | NULL |  |  |
| 6 | `to_value` | 変更後の値 | `text` | NULL |  |  |
| 7 | `body` | 本文 | `text` | NULL |  |  |
| 8 | `internal` | 社内メモ | `boolean` | NOT NULL | `false` |  |
| 9 | `created_at` | 日時 | `timestamp with time zone` | NOT NULL | `now()` |  |
| 10 | `from_user_id` | 変更前の利用者 | `uuid` | NULL |  | FK |
| 11 | `to_user_id` | 変更後の利用者 | `uuid` | NULL |  | FK |
| 12 | `from_name` | 変更前の名前 | `text` | NULL |  |  |
| 13 | `to_name` | 変更後の名前 | `text` | NULL |  |  |
| 14 | `rule_name` | 自動化のルール名 | `text` | NULL |  |  |
| 15 | `edited_at` | 編集日時 | `timestamp with time zone` | NULL |  |  |
| 16 | `deleted` | 削除済み | `boolean` | NOT NULL | `false` |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_activity_comment_has_body` | 検査 |  | `CHECK (((kind = 'COMMENTED'::text) = (body IS NOT NULL)))` |
| `request_activity_deleted_comments_are_empty` | 検査 |  | `CHECK (((NOT deleted) OR (body = ''::text)))` |
| `request_activity_has_one_actor` | 検査 |  | `CHECK (((actor_id IS NULL) <> (rule_name IS NULL)))` |
| `request_activity_kind_is_known` | 検査 |  | `CHECK ((kind = ANY (ARRAY['STATUS_CHANGED'::text, 'ASSIGNEE_CHANGED'::text, 'PRIORITY_CHANGED'::text, 'COMMENTED'::text, 'APPROVAL_DECIDED'::text, 'PROBLEM_LINKED'::text, 'CHANGE_PLANNED'::text, 'LABELS_CHANGED'::text, 'TEAM_CHANGED'::text, 'MOVED'::text])))` |
| `request_activity_names_fit_the_kind` | 検査 |  | `CHECK ( CASE kind WHEN 'STATUS_CHANGED'::text THEN ((from_name IS NOT NULL) AND (to_name IS NOT NULL)) WHEN 'MOVED'::text THEN ((from_name IS NOT NULL) AND (to_name IS NOT NULL)) WHEN 'TEAM_CHANGED'::text THEN true ELSE ((from_name IS NULL) AND (to_name IS NULL)) END)` |
| `request_activity_only_comments_are_internal` | 検査 |  | `CHECK (((kind = 'COMMENTED'::text) OR (NOT internal)))` |
| `request_activity_only_comments_change` | 検査 |  | `CHECK (((kind = 'COMMENTED'::text) OR ((edited_at IS NULL) AND (NOT deleted))))` |
| `request_activity_values_fit_the_kind` | 検査 |  | `CHECK ( CASE kind WHEN 'ASSIGNEE_CHANGED'::text THEN ((from_value IS NULL) AND (to_value IS NULL) AND (from_user_id IS DISTINCT FROM to_user_id)) WHEN 'COMMENTED'::text THEN ((from_value IS NULL) AND (to_value IS NULL) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) WHEN 'APPROVAL_DECIDED'::text THEN ((from_value IS NULL) AND (to_value = ANY (ARRAY['APPROVED'::text, 'DECLINED'::text])) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) WHEN 'PROBLEM_LINKED'::text THEN ((from_value IS DISTINCT FROM to_value) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) WHEN 'CHANGE_PLANNED'::text THEN ((from_value IS NULL) AND (to_value = ANY (ARRAY['LOW'::text, 'MEDIUM'::text, 'HIGH'::text])) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) WHEN 'LABELS_CHANGED'::text THEN ((from_value IS NOT NULL) AND (to_value IS NOT NULL) AND (from_value <> to_value) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) WHEN 'TEAM_CHANGED'::text THEN ((from_value IS NULL) AND (to_value IS NULL) AND (from_name IS DISTINCT FROM to_name) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) ELSE ((from_value IS NOT NULL) AND (to_value IS NOT NULL) AND (from_user_id IS NULL) AND (to_user_id IS NULL)) END)` |
| `request_activity_actor_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (actor_id) REFERENCES users(id)` |
| `request_activity_from_user_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (from_user_id) REFERENCES users(id)` |
| `request_activity_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_activity_to_user_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (to_user_id) REFERENCES users(id)` |
| `request_activity_pkey` | 主キー |  | `PRIMARY KEY (id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_activity_actor_id_idx` |  |  | `btree (actor_id)` |
| `request_activity_from_user_id_idx` |  |  | `btree (from_user_id)` |
| `request_activity_pkey` | 一意 | 制約 | `btree (id)` |
| `request_activity_request` |  |  | `btree (request_id, created_at, id)` |
| `request_activity_to_user_id_idx` |  |  | `btree (to_user_id)` |

#### activity_mentions

論理名: メンション / 主題領域: 依頼 / 作成したマイグレーション: `V44__create_activity_mentions.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `activity_id` | コメント | `uuid` | NOT NULL |  | FK, PK |
| 2 | `user_id` | 利用者 | `uuid` | NOT NULL |  | FK, PK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `activity_mentions_activity_id_fkey` | 外部キー | [`request_activity`](#request_activity) | `FOREIGN KEY (activity_id) REFERENCES request_activity(id) ON DELETE CASCADE` |
| `activity_mentions_user_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (user_id) REFERENCES users(id)` |
| `activity_mentions_pkey` | 主キー |  | `PRIMARY KEY (activity_id, user_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `activity_mentions_pkey` | 一意 | 制約 | `btree (activity_id, user_id)` |
| `activity_mentions_user_id_idx` |  |  | `btree (user_id)` |

#### attachments

論理名: 添付ファイル / 主題領域: 依頼 / 作成したマイグレーション: `V35__create_attachments.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 添付ファイル ID | `uuid` | NOT NULL |  | PK |
| 2 | `uploader_id` | アップロードした人 | `uuid` | NOT NULL |  | FK |
| 3 | `activity_id` | コメント | `uuid` | NULL |  | FK |
| 4 | `file_name` | ファイル名 | `text` | NOT NULL |  |  |
| 5 | `content_type` | 種類 | `text` | NOT NULL |  |  |
| 6 | `size_bytes` | 大きさ | `integer` | NOT NULL |  |  |
| 7 | `content` | 内容 | `bytea` | NOT NULL |  |  |
| 8 | `uploaded_at` | アップロード日時 | `timestamp with time zone` | NOT NULL | `clock_timestamp()` |  |
| 9 | `request_id` | 依頼 | `uuid` | NULL |  | FK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `attachments_on_a_request_or_a_comment` | 検査 |  | `CHECK (((request_id IS NULL) OR (activity_id IS NULL)))` |
| `attachments_size_matches_content` | 検査 |  | `CHECK (((size_bytes > 0) AND (size_bytes = octet_length(content))))` |
| `attachments_activity_id_fkey` | 外部キー | [`request_activity`](#request_activity) | `FOREIGN KEY (activity_id) REFERENCES request_activity(id) ON DELETE CASCADE` |
| `attachments_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `attachments_uploader_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (uploader_id) REFERENCES users(id)` |
| `attachments_pkey` | 主キー |  | `PRIMARY KEY (id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `attachments_activity_id_idx` |  |  | `btree (activity_id)` |
| `attachments_pkey` | 一意 | 制約 | `btree (id)` |
| `attachments_request_id_idx` |  |  | `btree (request_id)` |
| `attachments_uploader_id_idx` |  |  | `btree (uploader_id)` |

#### request_participants

論理名: 依頼の関係者 / 主題領域: 依頼 / 作成したマイグレーション: `V24__create_request_participants.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `user_id` | 関係者 | `uuid` | NOT NULL |  | FK, PK |
| 3 | `added_at` | 追加日時 | `timestamp with time zone` | NOT NULL | `now()` |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_participants_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_participants_user_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (user_id) REFERENCES users(id)` |
| `request_participants_pkey` | 主キー |  | `PRIMARY KEY (request_id, user_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_participants_pkey` | 一意 | 制約 | `btree (request_id, user_id)` |
| `request_participants_user_id_idx` |  |  | `btree (user_id)` |

#### request_labels

論理名: 依頼のラベル / 主題領域: 依頼 / 作成したマイグレーション: `V41__create_request_labels.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `label` | ラベル | `text` | NOT NULL |  | PK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_labels_label_check` | 検査 |  | `CHECK (((label <> ''::text) AND (length(label) <= 50) AND (label !~ '\s'::text)))` |
| `request_labels_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_labels_pkey` | 主キー |  | `PRIMARY KEY (request_id, label)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_labels_label_idx` |  |  | `btree (label)` |
| `request_labels_pkey` | 一意 | 制約 | `btree (request_id, label)` |

#### request_links

論理名: 依頼の関連 / 主題領域: 依頼 / 作成したマイグレーション: `V25__create_request_links.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 関連 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `from_id` | 関連元の依頼 | `uuid` | NOT NULL |  | FK, UQ |
| 3 | `to_id` | 関連先の依頼 | `uuid` | NOT NULL |  | FK, UQ |
| 4 | `kind` | 種類 | `text` | NOT NULL |  |  |
| 5 | `created_at` | 作成日時 | `timestamp with time zone` | NOT NULL | `now()` |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_links_kind_is_known` | 検査 |  | `CHECK ((kind = ANY (ARRAY['RELATES'::text, 'DUPLICATES'::text, 'BLOCKS'::text])))` |
| `request_links_not_to_itself` | 検査 |  | `CHECK ((from_id <> to_id))` |
| `request_links_from_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (from_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_links_to_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (to_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_links_pkey` | 主キー |  | `PRIMARY KEY (id)` |
| `request_links_once` | 一意 |  | `UNIQUE (from_id, to_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_links_once` | 一意 | 制約 | `btree (from_id, to_id)` |
| `request_links_pkey` | 一意 | 制約 | `btree (id)` |
| `request_links_to_id_idx` |  |  | `btree (to_id)` |

#### request_key_aliases

論理名: 依頼の元の番号 / 主題領域: 依頼 / 作成したマイグレーション: `V109__create_request_key_aliases.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `service_id` | サービス | `uuid` | NOT NULL |  | FK, PK |
| 2 | `number` | 連番 | `integer` | NOT NULL |  | PK |
| 3 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_key_aliases_number_is_positive` | 検査 |  | `CHECK ((number > 0))` |
| `request_key_aliases_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_key_aliases_service_id_fkey` | 外部キー | [`services`](platform.md#services) [platform] | `FOREIGN KEY (service_id) REFERENCES services(id)` |
| `request_key_aliases_pkey` | 主キー |  | `PRIMARY KEY (service_id, number)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_key_aliases_pkey` | 一意 | 制約 | `btree (service_id, number)` |
| `request_key_aliases_request_id_idx` |  |  | `btree (request_id)` |

### 承認 の表

#### request_approvals

論理名: 依頼の承認 / 主題領域: 承認 / 作成したマイグレーション: `V13__create_approvals.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 承認 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK |
| 3 | `status_id` | 承認を待つステータス | `uuid` | NOT NULL |  | FK |
| 4 | `approved_status_id` | 承認したときのステータス | `uuid` | NOT NULL |  | FK |
| 5 | `declined_status_id` | 却下したときのステータス | `uuid` | NOT NULL |  | FK |
| 6 | `created_at` | 作成日時 | `timestamp with time zone` | NOT NULL | `now()` |  |
| 7 | `approvals_needed` | 必要な承認の数 | `integer` | NOT NULL | `1` |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_approvals_approvals_needed_in_range` | 検査 |  | `CHECK (((approvals_needed >= 1) AND (approvals_needed <= 10)))` |
| `request_approvals_approved_status_id_fkey` | 外部キー | [`workflow_statuses`](platform.md#workflow_statuses) [platform] | `FOREIGN KEY (approved_status_id) REFERENCES workflow_statuses(id) ON DELETE CASCADE` |
| `request_approvals_declined_status_id_fkey` | 外部キー | [`workflow_statuses`](platform.md#workflow_statuses) [platform] | `FOREIGN KEY (declined_status_id) REFERENCES workflow_statuses(id) ON DELETE CASCADE` |
| `request_approvals_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_approvals_status_id_fkey` | 外部キー | [`workflow_statuses`](platform.md#workflow_statuses) [platform] | `FOREIGN KEY (status_id) REFERENCES workflow_statuses(id) ON DELETE CASCADE` |
| `request_approvals_pkey` | 主キー |  | `PRIMARY KEY (id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_approvals_approved_status_id_idx` |  |  | `btree (approved_status_id)` |
| `request_approvals_declined_status_id_idx` |  |  | `btree (declined_status_id)` |
| `request_approvals_one_per_request` | 一意 |  | `btree (request_id)` |
| `request_approvals_pkey` | 一意 | 制約 | `btree (id)` |
| `request_approvals_status_id_idx` |  |  | `btree (status_id)` |

#### request_approval_approvers

論理名: 依頼の承認者 / 主題領域: 承認 / 作成したマイグレーション: `V13__create_approvals.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `approval_id` | 承認 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `user_id` | 承認者 | `uuid` | NOT NULL |  | FK, PK |
| 3 | `approved_at` | 承認日時 | `timestamp with time zone` | NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_approval_approvers_approval_id_fkey` | 外部キー | [`request_approvals`](#request_approvals) | `FOREIGN KEY (approval_id) REFERENCES request_approvals(id) ON DELETE CASCADE` |
| `request_approval_approvers_user_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE` |
| `request_approval_approvers_pkey` | 主キー |  | `PRIMARY KEY (approval_id, user_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_approval_approvers_pkey` | 一意 | 制約 | `btree (approval_id, user_id)` |
| `request_approval_approvers_user_id_idx` |  |  | `btree (user_id)` |

### エージェント用フィールドとタスク の表

#### staff_fields

論理名: エージェント用フィールド / 主題領域: エージェント用フィールドとタスク / 作成したマイグレーション: `V50__create_staff_fields.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | フィールド ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `service_id` | サービス | `uuid` | NOT NULL |  | FK, UQ |
| 3 | `label` | ラベル | `text` | NOT NULL |  | UQ |
| 4 | `kind` | 種類 | `text` | NOT NULL |  |  |
| 5 | `options` | 選択肢 | `text[]` | NOT NULL | `'{}'::text[]` |  |
| 6 | `position` | 表示順 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `staff_fields_kind_is_known` | 検査 |  | `CHECK ((kind = ANY (ARRAY['SHORT_TEXT'::text, 'LONG_TEXT'::text, 'SELECT'::text, 'MULTI_SELECT'::text, 'DATE'::text, 'NUMBER'::text, 'CHECKBOX'::text, 'USER'::text])))` |
| `staff_fields_service_id_fkey` | 外部キー | [`services`](platform.md#services) [platform] | `FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE CASCADE` |
| `staff_fields_pkey` | 主キー |  | `PRIMARY KEY (id)` |
| `staff_fields_service_id_label_key` | 一意 |  | `UNIQUE (service_id, label) DEFERRABLE INITIALLY DEFERRED` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `staff_fields_pkey` | 一意 | 制約 | `btree (id)` |
| `staff_fields_service_id_label_key` | 一意 | 制約 | `btree (service_id, label)` |

#### staff_field_values

論理名: エージェント用フィールドの値 / 主題領域: エージェント用フィールドとタスク / 作成したマイグレーション: `V50__create_staff_fields.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `field_id` | フィールド | `uuid` | NOT NULL |  | FK, PK |
| 3 | `value` | 値 | `text` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `staff_field_values_field_id_fkey` | 外部キー | [`staff_fields`](#staff_fields) | `FOREIGN KEY (field_id) REFERENCES staff_fields(id) ON DELETE CASCADE` |
| `staff_field_values_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `staff_field_values_pkey` | 主キー |  | `PRIMARY KEY (request_id, field_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `staff_field_values_field_id_idx` |  |  | `btree (field_id)` |
| `staff_field_values_pkey` | 一意 | 制約 | `btree (request_id, field_id)` |

#### request_type_tasks

論理名: 依頼タイプのタスクのひな形 / 主題領域: エージェント用フィールドとタスク / 作成したマイグレーション: `V80__add_task_templates.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | ひな形 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `request_type_id` | 依頼タイプ | `uuid` | NOT NULL |  | FK, UQ |
| 3 | `position` | 表示順 | `integer` | NOT NULL |  | UQ |
| 4 | `title` | タイトル | `text` | NOT NULL |  |  |
| 5 | `team_id` | チーム | `uuid` | NULL |  | FK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_type_tasks_title_is_not_blank` | 検査 |  | `CHECK ((btrim(title) <> ''::text))` |
| `request_type_tasks_request_type_id_fkey` | 外部キー | [`request_types`](platform.md#request_types) [platform] | `FOREIGN KEY (request_type_id) REFERENCES request_types(id) ON DELETE CASCADE` |
| `request_type_tasks_team_id_fkey` | 外部キー | [`teams`](platform.md#teams) [platform] | `FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE SET NULL (team_id)` |
| `request_type_tasks_pkey` | 主キー |  | `PRIMARY KEY (id)` |
| `request_type_tasks_request_type_id_position_key` | 一意 |  | `UNIQUE (request_type_id, "position")` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_type_tasks_pkey` | 一意 | 制約 | `btree (id)` |
| `request_type_tasks_request_type_id_position_key` | 一意 | 制約 | `btree (request_type_id, "position")` |
| `request_type_tasks_team_id_idx` |  |  | `btree (team_id)` |

#### request_tasks

論理名: 依頼のタスク / 主題領域: エージェント用フィールドとタスク / 作成したマイグレーション: `V79__create_request_tasks.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | タスク ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK |
| 3 | `title` | タイトル | `text` | NOT NULL |  |  |
| 4 | `team_id` | チーム | `uuid` | NULL |  | FK |
| 5 | `assignee_id` | 担当者 | `uuid` | NULL |  | FK |
| 6 | `status` | 状態 | `text` | NOT NULL |  |  |
| 7 | `created_by` | 作った人 | `uuid` | NULL |  | FK |
| 8 | `created_at` | 作成日時 | `timestamp with time zone` | NOT NULL | `now()` |  |
| 9 | `completed_at` | 完了日時 | `timestamp with time zone` | NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_tasks_are_completed_when_done` | 検査 |  | `CHECK (((status = 'DONE'::text) = (completed_at IS NOT NULL)))` |
| `request_tasks_status_is_known` | 検査 |  | `CHECK ((status = ANY (ARRAY['TODO'::text, 'IN_PROGRESS'::text, 'DONE'::text])))` |
| `request_tasks_title_is_not_blank` | 検査 |  | `CHECK ((btrim(title) <> ''::text))` |
| `request_tasks_assignee_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (assignee_id) REFERENCES users(id)` |
| `request_tasks_created_by_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| `request_tasks_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_tasks_team_id_fkey` | 外部キー | [`teams`](platform.md#teams) [platform] | `FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE SET NULL (team_id)` |
| `request_tasks_pkey` | 主キー |  | `PRIMARY KEY (id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_tasks_assignee_id_idx` |  |  | `btree (assignee_id)` |
| `request_tasks_created_by_idx` |  |  | `btree (created_by)` |
| `request_tasks_pkey` | 一意 | 制約 | `btree (id)` |
| `request_tasks_request_id_idx` |  |  | `btree (request_id)` |
| `request_tasks_team_id_idx` |  |  | `btree (team_id)` |

#### request_assessments

論理名: 依頼の影響度と緊急度 / 主題領域: エージェント用フィールドとタスク / 作成したマイグレーション: `V83__create_request_assessments.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `impact` | 影響度 | `text` | NOT NULL |  |  |
| 3 | `urgency` | 緊急度 | `text` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_assessments_impact_is_known` | 検査 |  | `CHECK ((impact = ANY (ARRAY['HIGH'::text, 'MEDIUM'::text, 'LOW'::text])))` |
| `request_assessments_urgency_is_known` | 検査 |  | `CHECK ((urgency = ANY (ARRAY['HIGH'::text, 'MEDIUM'::text, 'LOW'::text])))` |
| `request_assessments_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_assessments_pkey` | 主キー |  | `PRIMARY KEY (request_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_assessments_pkey` | 一意 | 制約 | `btree (request_id)` |

### SLA の表

#### service_sla_goals

論理名: サービスの SLA 目標 / 主題領域: SLA / 作成したマイグレーション: `V105__rename_support_desks_to_services.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `service_id` | サービス | `uuid` | NOT NULL |  | FK, PK |
| 2 | `metric` | 指標 | `text` | NOT NULL |  | PK |
| 3 | `priority` | 優先度 | `text` | NOT NULL |  | PK |
| 4 | `target_minutes` | 目標の分 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `service_sla_goals_metric_is_known` | 検査 |  | `CHECK ((metric = ANY (ARRAY['FIRST_RESPONSE'::text, 'RESOLUTION'::text])))` |
| `service_sla_goals_priority_is_known` | 検査 |  | `CHECK ((priority = ANY (ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text])))` |
| `service_sla_goals_target_fits` | 検査 |  | `CHECK (((target_minutes >= 1) AND (target_minutes <= 60000)))` |
| `service_sla_goals_service_id_fkey` | 外部キー | [`services`](platform.md#services) [platform] | `FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE CASCADE` |
| `service_sla_goals_pkey` | 主キー |  | `PRIMARY KEY (service_id, metric, priority)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `service_sla_goals_pkey` | 一意 | 制約 | `btree (service_id, metric, priority)` |

#### request_type_sla_goals

論理名: 依頼タイプの SLA 目標 / 主題領域: SLA / 作成したマイグレーション: `V60__create_request_type_sla_goals.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_type_id` | 依頼タイプ | `uuid` | NOT NULL |  | FK, PK |
| 2 | `metric` | 指標 | `text` | NOT NULL |  | PK |
| 3 | `priority` | 優先度 | `text` | NOT NULL |  | PK |
| 4 | `target_minutes` | 目標の分 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_type_sla_goals_metric_is_known` | 検査 |  | `CHECK ((metric = ANY (ARRAY['FIRST_RESPONSE'::text, 'RESOLUTION'::text])))` |
| `request_type_sla_goals_priority_is_known` | 検査 |  | `CHECK ((priority = ANY (ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text])))` |
| `request_type_sla_goals_target_fits` | 検査 |  | `CHECK (((target_minutes >= 1) AND (target_minutes <= 60000)))` |
| `request_type_sla_goals_request_type_id_fkey` | 外部キー | [`request_types`](platform.md#request_types) [platform] | `FOREIGN KEY (request_type_id) REFERENCES request_types(id) ON DELETE CASCADE` |
| `request_type_sla_goals_pkey` | 主キー |  | `PRIMARY KEY (request_type_id, metric, priority)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_type_sla_goals_pkey` | 一意 | 制約 | `btree (request_type_id, metric, priority)` |

#### plan_sla_calendars

論理名: プランの SLA を測る時間 / 主題領域: SLA / 作成したマイグレーション: `V96__apply_plan_service_levels.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `plan_id` | プラン | `uuid` | NOT NULL |  | FK, PK |
| 2 | `around_the_clock` | 24 時間 365 日 | `boolean` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `plan_sla_calendars_plan_id_fkey` | 外部キー | [`service_plans`](configuration.md#service_plans) [configuration] | `FOREIGN KEY (plan_id) REFERENCES service_plans(id) ON DELETE CASCADE` |
| `plan_sla_calendars_pkey` | 主キー |  | `PRIMARY KEY (plan_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `plan_sla_calendars_pkey` | 一意 | 制約 | `btree (plan_id)` |

#### plan_sla_goals

論理名: プランの SLA 目標 / 主題領域: SLA / 作成したマイグレーション: `V96__apply_plan_service_levels.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `plan_id` | プラン | `uuid` | NOT NULL |  | FK, PK |
| 2 | `metric` | 指標 | `text` | NOT NULL |  | PK |
| 3 | `priority` | 優先度 | `text` | NOT NULL |  | PK |
| 4 | `target_minutes` | 目標の分 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `plan_sla_goals_metric_is_known` | 検査 |  | `CHECK ((metric = ANY (ARRAY['FIRST_RESPONSE'::text, 'RESOLUTION'::text])))` |
| `plan_sla_goals_priority_is_known` | 検査 |  | `CHECK ((priority = ANY (ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text])))` |
| `plan_sla_goals_target_fits` | 検査 |  | `CHECK (((target_minutes >= 1) AND (target_minutes <= 60000)))` |
| `plan_sla_goals_plan_id_fkey` | 外部キー | [`service_plans`](configuration.md#service_plans) [configuration] | `FOREIGN KEY (plan_id) REFERENCES service_plans(id) ON DELETE CASCADE` |
| `plan_sla_goals_pkey` | 主キー |  | `PRIMARY KEY (plan_id, metric, priority)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `plan_sla_goals_pkey` | 一意 | 制約 | `btree (plan_id, metric, priority)` |

#### plan_sla_metric_goals

論理名: プランの独自の指標の目標 / 主題領域: SLA / 作成したマイグレーション: `V96__apply_plan_service_levels.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `plan_id` | プラン | `uuid` | NOT NULL |  | FK, PK |
| 2 | `metric_name` | 指標の名前 | `text` | NOT NULL |  | PK |
| 3 | `priority` | 優先度 | `text` | NOT NULL |  | PK |
| 4 | `target_minutes` | 目標の分 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `plan_sla_metric_goals_priority_is_known` | 検査 |  | `CHECK ((priority = ANY (ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text])))` |
| `plan_sla_metric_goals_target_fits` | 検査 |  | `CHECK (((target_minutes >= 1) AND (target_minutes <= 60000)))` |
| `plan_sla_metric_goals_plan_id_fkey` | 外部キー | [`service_plans`](configuration.md#service_plans) [configuration] | `FOREIGN KEY (plan_id) REFERENCES service_plans(id) ON DELETE CASCADE` |
| `plan_sla_metric_goals_pkey` | 主キー |  | `PRIMARY KEY (plan_id, metric_name, priority)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `plan_sla_metric_goals_pkey` | 一意 | 制約 | `btree (plan_id, metric_name, priority)` |

#### sla_metrics

論理名: SLA の指標 / 主題領域: SLA / 作成したマイグレーション: `V61__create_sla_metrics.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 指標 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `service_id` | サービス | `uuid` | NOT NULL |  | FK, UQ |
| 3 | `name` | 名前 | `text` | NOT NULL |  | UQ |
| 4 | `starts_on` | 開始の条件 | `text` | NOT NULL |  |  |
| 5 | `stops_on` | 停止の条件 | `text` | NOT NULL |  |  |
| 6 | `paused_in` | 一時停止するステータス分類 | `text[]` | NOT NULL | `'{}'::text[]` |  |
| 7 | `position` | 表示順 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `sla_metrics_paused_in_is_known` | 検査 |  | `CHECK ((paused_in <@ ARRAY['WAITING_FOR_SUPPORT'::text, 'IN_PROGRESS'::text, 'WAITING_FOR_CUSTOMER'::text, 'RESOLVED'::text, 'CLOSED'::text]))` |
| `sla_metrics_starts_on_is_known` | 検査 |  | `CHECK ((starts_on = ANY (ARRAY['REQUEST_CREATED'::text, 'WORK_STARTED'::text])))` |
| `sla_metrics_stops_on_is_known` | 検査 |  | `CHECK ((stops_on = ANY (ARRAY['FIRST_REPLY'::text, 'WORK_STARTED'::text, 'RESOLVED'::text])))` |
| `sla_metrics_service_id_fkey` | 外部キー | [`services`](platform.md#services) [platform] | `FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE CASCADE` |
| `sla_metrics_pkey` | 主キー |  | `PRIMARY KEY (id)` |
| `sla_metrics_service_id_name_key` | 一意 |  | `UNIQUE (service_id, name)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `sla_metrics_pkey` | 一意 | 制約 | `btree (id)` |
| `sla_metrics_service_id_name_key` | 一意 | 制約 | `btree (service_id, name)` |

#### sla_metric_goals

論理名: SLA の指標の目標 / 主題領域: SLA / 作成したマイグレーション: `V61__create_sla_metrics.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `metric_id` | 指標 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `priority` | 優先度 | `text` | NOT NULL |  | PK |
| 3 | `target_minutes` | 目標の分 | `integer` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `sla_metric_goals_priority_is_known` | 検査 |  | `CHECK ((priority = ANY (ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text])))` |
| `sla_metric_goals_target_fits` | 検査 |  | `CHECK (((target_minutes >= 1) AND (target_minutes <= 60000)))` |
| `sla_metric_goals_metric_id_fkey` | 外部キー | [`sla_metrics`](#sla_metrics) | `FOREIGN KEY (metric_id) REFERENCES sla_metrics(id) ON DELETE CASCADE` |
| `sla_metric_goals_pkey` | 主キー |  | `PRIMARY KEY (metric_id, priority)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `sla_metric_goals_pkey` | 一意 | 制約 | `btree (metric_id, priority)` |

### 依頼とほかの情報の結び付き の表

#### request_assets

論理名: 依頼の資産 / 主題領域: 依頼とほかの情報の結び付き / 作成したマイグレーション: `V20__create_assets.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `asset_id` | 資産 | `uuid` | NOT NULL |  | FK, PK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_assets_asset_id_fkey` | 外部キー | [`assets`](configuration.md#assets) [configuration] | `FOREIGN KEY (asset_id) REFERENCES assets(id) ON DELETE CASCADE` |
| `request_assets_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_assets_pkey` | 主キー |  | `PRIMARY KEY (request_id, asset_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_assets_asset_id_idx` |  |  | `btree (asset_id)` |
| `request_assets_pkey` | 一意 | 制約 | `btree (request_id, asset_id)` |

#### request_articles

論理名: 依頼から作った記事 / 主題領域: 依頼とほかの情報の結び付き / 作成したマイグレーション: `V85__create_request_articles.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `article_id` | 記事 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `request_articles_article_id_fkey` | 外部キー | [`articles`](selfservice.md#articles) [selfservice] | `FOREIGN KEY (article_id) REFERENCES articles(id) ON DELETE CASCADE` |
| `request_articles_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `request_articles_pkey` | 主キー |  | `PRIMARY KEY (article_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `request_articles_pkey` | 一意 | 制約 | `btree (article_id)` |
| `request_articles_request_id_idx` |  |  | `btree (request_id)` |

### 対応の支援 の表

#### reply_templates

論理名: 返信の定型文 / 主題領域: 対応の支援 / 作成したマイグレーション: `V43__create_reply_templates.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | 定型文 ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `service_id` | サービス | `uuid` | NOT NULL |  | FK, UQ |
| 3 | `name` | 名前 | `text` | NOT NULL |  | UQ |
| 4 | `body` | 本文 | `text` | NOT NULL |  |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `reply_templates_service_id_fkey` | 外部キー | [`services`](platform.md#services) [platform] | `FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE CASCADE` |
| `reply_templates_pkey` | 主キー |  | `PRIMARY KEY (id)` |
| `reply_templates_service_id_name_key` | 一意 |  | `UNIQUE (service_id, name)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `reply_templates_pkey` | 一意 | 制約 | `btree (id)` |
| `reply_templates_service_id_name_key` | 一意 | 制約 | `btree (service_id, name)` |

#### saved_queue_filters

論理名: 保存フィルター / 主題領域: 対応の支援 / 作成したマイグレーション: `V10__create_saved_queue_filters.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `id` | フィルター ID | `uuid` | NOT NULL | `uuidv7()` | PK |
| 2 | `owner_id` | 持ち主 | `uuid` | NOT NULL |  | FK |
| 3 | `name` | 名前 | `text` | NOT NULL |  |  |
| 4 | `shared` | 共有 | `boolean` | NOT NULL |  |  |
| 5 | `service_keys` | サービスのキー | `text[]` | NOT NULL |  |  |
| 6 | `request_type_ids` | 依頼タイプ | `uuid[]` | NOT NULL |  |  |
| 7 | `statuses` | ステータス分類 | `text[]` | NOT NULL |  |  |
| 8 | `priorities` | 優先度 | `text[]` | NOT NULL |  |  |
| 9 | `assignee_me` | 自分が担当 | `boolean` | NOT NULL |  |  |
| 10 | `assignee_unassigned` | 未割り当て | `boolean` | NOT NULL |  |  |
| 11 | `assignee_ids` | 担当者 | `uuid[]` | NOT NULL |  |  |
| 12 | `sla` | SLA | `text` | NOT NULL |  |  |
| 13 | `work_categories` | 作業の分類 | `text[]` | NOT NULL | `'{}'::text[]` |  |
| 14 | `search_text` | 検索文字列 | `text` | NOT NULL | `''::text` |  |
| 15 | `labels` | ラベル | `text[]` | NOT NULL | `'{}'::text[]` |  |
| 16 | `reporter_text` | 報告者の文字列 | `text` | NOT NULL | `''::text` |  |
| 17 | `created_within_days` | 作成からの日数 | `integer` | NULL |  |  |
| 18 | `not_updated_for_days` | 更新のない日数 | `integer` | NULL |  |  |
| 19 | `queue_order` | 並び順 | `text` | NOT NULL | `'RECENTLY_UPDATED'::text` |  |
| 20 | `team_ids` | チーム | `uuid[]` | NOT NULL | `'{}'::uuid[]` |  |
| 21 | `organization_ids` | 報告者の組織 | `uuid[]` | NOT NULL | `'{}'::uuid[]` |  |
| 22 | `plan_ids` | プラン | `uuid[]` | NOT NULL | `'{}'::uuid[]` |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `saved_queue_filters_created_within_days_check` | 検査 |  | `CHECK (((created_within_days >= 1) AND (created_within_days <= 365)))` |
| `saved_queue_filters_not_updated_for_days_check` | 検査 |  | `CHECK (((not_updated_for_days >= 1) AND (not_updated_for_days <= 365)))` |
| `saved_queue_filters_priorities_is_known` | 検査 |  | `CHECK ((priorities <@ ARRAY['HIGHEST'::text, 'HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'LOWEST'::text]))` |
| `saved_queue_filters_queue_order_is_known` | 検査 |  | `CHECK ((queue_order = ANY (ARRAY['RECENTLY_UPDATED'::text, 'LEAST_RECENTLY_UPDATED'::text, 'NEWEST'::text, 'OLDEST'::text, 'PRIORITY'::text, 'ORGANIZATION'::text])))` |
| `saved_queue_filters_sla_is_known` | 検査 |  | `CHECK ((sla = ANY (ARRAY['ANY'::text, 'AT_RISK'::text, 'BREACHED'::text])))` |
| `saved_queue_filters_statuses_is_known` | 検査 |  | `CHECK ((statuses <@ ARRAY['WAITING_FOR_SUPPORT'::text, 'IN_PROGRESS'::text, 'WAITING_FOR_CUSTOMER'::text, 'RESOLVED'::text, 'CLOSED'::text]))` |
| `saved_queue_filters_work_categories_is_known` | 検査 |  | `CHECK ((work_categories <@ ARRAY['SERVICE_REQUEST'::text, 'INCIDENT'::text, 'PROBLEM'::text, 'CHANGE'::text]))` |
| `saved_queue_filters_owner_id_fkey` | 外部キー | [`users`](platform.md#users) [platform] | `FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE` |
| `saved_queue_filters_pkey` | 主キー |  | `PRIMARY KEY (id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `saved_queue_filters_owner_name_key` | 一意 |  | `btree (owner_id, name)` |
| `saved_queue_filters_pkey` | 一意 | 制約 | `btree (id)` |

#### satisfaction_ratings

論理名: 満足度の評価 / 主題領域: 対応の支援 / 作成したマイグレーション: `V22__create_satisfaction_ratings.sql`

| # | 列 | 論理名 | 型 | NULL | 既定値 | キー |
| ---: | --- | --- | --- | --- | --- | --- |
| 1 | `request_id` | 依頼 | `uuid` | NOT NULL |  | FK, PK |
| 2 | `rating` | 評価 | `smallint` | NOT NULL |  |  |
| 3 | `comment` | コメント | `text` | NOT NULL | `''::text` |  |
| 4 | `rated_at` | 評価日時 | `timestamp with time zone` | NOT NULL | `now()` |  |

制約

| 名前 | 種類 | 参照先 | 定義 |
| --- | --- | --- | --- |
| `satisfaction_ratings_rating_is_in_range` | 検査 |  | `CHECK (((rating >= 1) AND (rating <= 5)))` |
| `satisfaction_ratings_request_id_fkey` | 外部キー | [`service_requests`](#service_requests) | `FOREIGN KEY (request_id) REFERENCES service_requests(id) ON DELETE CASCADE` |
| `satisfaction_ratings_pkey` | 主キー |  | `PRIMARY KEY (request_id)` |

索引

| 名前 | 一意 | 制約の索引 | 定義 |
| --- | --- | --- | --- |
| `satisfaction_ratings_pkey` | 一意 | 制約 | `btree (request_id)` |
