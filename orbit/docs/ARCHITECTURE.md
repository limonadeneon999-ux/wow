# Architecture d'ORBIT

```mermaid
flowchart TD
    subgraph Capteurs
        SC[Sensor.TYPE_STEP_COUNTER] --> SVC[StepTrackingService<br/>service de premier plan]
        GPS[LocationManager] --> WS[WalkSessionService]
    end

    subgraph Persistance
        ROOM[(Room orbit.db<br/>jours + marches)]
        PREF[(DataStore préférences)]
        DRAFT[[Brouillons de marche<br/>fichiers atomiques]]
    end

    subgraph Domaine
        SVC --> ENG[StepCounterEngine<br/>pur, testé]
        ENG --> REPO[StepsRepository]
        WS --> WREPO[WalkRepository]
        WS -.-> DRAFT
        REPO --> ROOM
        WREPO --> ROOM
        ROOM --> VM[OrbitViewModel<br/>StateFlow]
        PREF --> VM
        DOM[Insights / HistoryStats / Achievements<br/>Retention / MaintenancePolicy<br/>fonctions pures] --> VM
    end

    subgraph Interface
        VM --> HOME[Accueil<br/>anneau animé]
        VM --> STATS[Statistiques]
        VM --> HIST[Historique]
        VM --> ACH[Réussites]
        VM --> SET[Paramètres]
        VM --> WALK[Marche<br/>carte MapLibre / radar]
        VM --> WIDGET[Widget RemoteViews]
        VM --> SHORT[Raccourcis + tuile QS]
    end

    subgraph Entrées / sorties
        CSV[Export / import CSV, JSON, GPX<br/>via SAF]
        BKP[Sauvegarde chiffrée]
        MAP[[Tuiles OpenStreetMap<br/>uniquement en mode marche]]
        SET --> CSV
        SET --> BKP
        WALK --> MAP
    end
```

Règles structurantes :

- Le moteur de comptage ne dépend ni d'Android ni de Room : il reçoit une lecture
  et un état, il renvoie un delta. Toute la logique de minuit, de redémarrage et
  de valeurs aberrantes est donc testable sans appareil.
- L'interface ne calcule aucune statistique elle-même : elle affiche ce que le
  domaine a produit à partir des journées réellement enregistrées.
- Aucune valeur n'est inventée : une journée absente n'est pas affichée comme
  « 0 pas mesuré », elle est absente.
