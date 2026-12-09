# 🔨 Bidding Platform : plateforme d'enchères en microservices

Plateforme d'enchères en temps réel construite avec **Spring Boot 3**, **Spring Cloud** (Gateway + Eureka), **Kafka**, **RabbitMQ** et **WebFlux**.
Les utilisateurs s'inscrivent, alimentent un portefeuille, créent des enchères et misent en temps réel. Les fonds sont réservés, libérés ou débités automatiquement selon l'issue de l'enchère.

---

## 📐 Architecture

```
                         ┌──────────────────┐
   Client  ───────────►  │   API Gateway    │  (JWT, CORS, routage lb://)
                         │      :8080       │
                         └────────┬─────────┘
                                  │  découverte via Eureka (:8761)
          ┌───────────────────────┼────────────────────────┐
          ▼                       ▼                        ▼
 ┌─────────────────┐   ┌────────────────────┐   ┌──────────────────────┐
 │ auth-wallet     │   │ auction-catalog    │   │ bidding-engine       │
 │ service         │   │ service  :8082     │   │ (WebFlux, SSE)       │
 │ Users + Wallets │   │ Catalogue + clôture│   │ Validation des mises │
 └─────────────────┘   └─────────┬──────────┘   └──────────┬───────────┘
        ▲                        │ Kafka                   │ Kafka
        │ REST                   │ auction-closed-events   │ bid-placed-events
        │                        ▼                         ▼
        │              ┌────────────────────────────────────────┐
        └──────────────│ settlement-notification-service        │
                       │ Consomme Kafka → règle les fonds       │
                       │ Publie des notifications → RabbitMQ    │
                       └────────────────────────────────────────┘
```

### Les services

| Service | Port | Rôle |
|---|---|---|
| `discovery-service` | 8761 | Serveur Eureka (annuaire des services) |
| `api-gateway` | 8080 | Point d'entrée unique, validation JWT, routage |
| `auth-wallet-service` | 8081 | Inscription, connexion (JWT), portefeuille (réserver / libérer / débiter) |
| `auction-catalog-service` | 8082 | Création et consultation des enchères, clôture automatique (scheduler 5 s) |
| `bidding-engine` | 8083 | Traitement des mises (**WebFlux**), flux temps réel SSE, événements Kafka |
| `settlement-notification-service` | 8084 | Règlement financier (Kafka) et notifications (RabbitMQ) |

---

## 🧩 Technologies

- **Java 17+**, **Spring Boot 3**, **Maven**
- **Spring Cloud Gateway** (WebFlux) + **Eureka** (discovery)
- **JWT** (jjwt, HMAC-SHA) : généré par `auth-wallet-service`, vérifié par la gateway
- **Spring Data JPA** + **MySQL** (`wallet_db`, `auction_db`)
- **Apache Kafka** : communication asynchrone entre services
- **RabbitMQ** : notifications (alerte de surenchère, reçu du gagnant)
- **Spring WebFlux** : `bidding-engine` (Mono/Flux, WebClient, Server-Sent Events)
- **Lombok**

---

## 🔄 Flux de communication

**Synchrone (REST via Eureka, `lb://`)**
- `bidding-engine` → `auction-catalog-service` : lecture de l'enchère et mise à jour de la meilleure offre
- `bidding-engine` → `auth-wallet-service` : réservation des fonds
- `settlement-notification-service` → `auth-wallet-service` : libération / règlement des fonds

**Asynchrone**

| Technologie | Topic / Queue | Producteur | Consommateur |
|---|---|---|---|
| Kafka | `bid-placed-events` | bidding-engine | settlement-notification-service |
| Kafka | `auction-closed-events` | auction-catalog-service | settlement-notification-service |
| RabbitMQ | `outbid.alert.queue` (`notification.outbid`) | settlement-notification-service | settlement-notification-service |
| RabbitMQ | `winner.receipt.queue` (`notification.winner`) | settlement-notification-service | settlement-notification-service |

**Scénario d'une mise**
1. Le client envoie `POST /api/bids` avec son JWT.
2. Le moteur vérifie l'enchère, réserve les fonds, met à jour le catalogue.
3. Un événement `bid-placed-events` est publié (Kafka) et diffusé en SSE.
4. Le service de règlement libère les fonds de l'ancien enchérisseur et envoie une alerte RabbitMQ.
5. À l'expiration, le catalogue publie `auction-closed-events` : le gagnant est débité et reçoit son reçu.

---

## 🔐 Sécurité

- La gateway valide le JWT (header `Authorization: Bearer <token>`) et transmet `X-User-Id` et `X-User-Role` aux services.
- Routes publiques : `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auctions/**`, `GET /api/bids/stream/**`.
- Toutes les autres routes nécessitent un token valide.

---

## ✅ Prérequis

- Java 17 ou plus
- Maven 3.9+
- MySQL (port **3307** dans la configuration actuelle)
- Apache Kafka (`localhost:9092`)
- RabbitMQ (`localhost:5672`)

Exemple avec Docker :

```bash
docker run -d --name mysql -p 3307:3306 -e MYSQL_ROOT_PASSWORD=root mysql:8
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:3-management
# Kafka : utiliser votre docker-compose ou une installation locale
```

Créer les bases de données :

```sql
CREATE DATABASE IF NOT EXISTS wallet_db;
CREATE DATABASE IF NOT EXISTS auction_db;
```

> ⚠️ Pensez à définir votre propre secret JWT : variable d'environnement `JWT_SECRET` (32 caractères minimum).

---

## 🚀 Ordre de démarrage

1. **discovery-service** (Eureka) → http://localhost:8761
2. **api-gateway**
3. **auth-wallet-service**
4. **auction-catalog-service**
5. **bidding-engine**
6. **settlement-notification-service**

Pour chaque service :

```bash
cd <nom-du-service>
mvn spring-boot:run
```

Vérifiez que tous les services apparaissent dans Eureka avant de tester.

---

## 📡 Exemples d'appels API (via la gateway :8080)

**Inscription**
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"secret123","initialBalance":1000}'
```

**Connexion**
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"secret123"}'
```
Réponse : `{ "token": "...", "userId": 1, "username": "alice" }`

**Créer une enchère** (JWT requis)
```bash
curl -X POST http://localhost:8080/api/auctions \
  -H "Authorization: Bearer <TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"title":"Montre vintage","description":"Années 60","startingPrice":100,"durationMinutes":10}'
```

**Lister les enchères ouvertes** (public)
```bash
curl http://localhost:8080/api/auctions
```

**Placer une mise** (JWT requis)
```bash
curl -X POST http://localhost:8080/api/bids \
  -H "Authorization: Bearer <TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"auctionId":1,"amount":150}'
```

**Suivre une enchère en temps réel (SSE, public)**
```bash
curl -N http://localhost:8080/api/bids/stream/1
```

**Consulter son portefeuille** (JWT requis)
```bash
curl http://localhost:8080/api/wallets/1 -H "Authorization: Bearer <TOKEN>"
```

---

## 🧪 Tests

```bash
mvn test
```

### Test de contrat

Un test de contrat vérifie que l'API exposée par `auth-wallet-service` respecte ce qu'attend son consommateur, `bidding-engine`, qui appelle `POST /api/wallets/{userId}/reserve` pour réserver les fonds d'un enchérisseur.

| | |
|---|---|
| **Classe** | `WalletReserveContractTest` (`auth-wallet-service`, package `contract`) |
| **Technologies** | JUnit 5, `@WebMvcTest`, `MockMvc`, `@MockitoBean` |
| **Fournisseur (provider)** | `auth-wallet-service` : `AuthWalletController` |
| **Consommateur (consumer)** | `bidding-engine` |

**Contrat vérifié**

Requête :
```http
POST /api/wallets/2/reserve
Content-Type: application/json

{ "amount": 500 }
```

Réponse attendue : `200 OK`
```json
{
  "userId": 2,
  "status": "RESERVED",
  "availableBalance": 4500.00,
  "reservedBalance": 500.00
}
```

Le test échoue si le fournisseur modifie le chemin, le format de la requête, le code HTTP ou la structure du JSON, ce qui évite de casser `bidding-engine` sans s'en rendre compte.

Lancer uniquement ce test :
```bash
cd auth-wallet-service
mvn test -Dtest=WalletReserveContractTest
```

---

## 📁 Structure du dépôt

```
bidding-platform/
├── api-gateway/
├── discovery-service/
├── auth-wallet-service/
├── auction-catalog-service/
├── bidding-engine/
├── settlement-notification-service/
├── init.sql
├── .gitignore
└── README.md
```

---

## 👤 Auteur

Projet réalisé par **Yasmine Bessaad** dans le cadre du module Microservices.