export interface paths {
    "/api/users/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get"];
        put: operations["update"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/takeoff-items/{id}/work-item": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["chooseWorkItemForLine"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sheets/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateSheet"];
        post?: never;
        delete: operations["removeSheet"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sheets/{id}/outline": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changeSheetOutline"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/projects/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_1"];
        put: operations["update_1"];
        post?: never;
        delete: operations["delete"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawings/{id}/units": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["confirmUnits"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-views/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateView"];
        post?: never;
        delete: operations["removeView"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-views/{id}/parameters": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["viewParameters"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-views/{id}/outline": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changeViewOutline"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections/removed-rules/{ruleId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["remove"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/detected-elements/{id}/work-item": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["chooseWorkItem"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/detected-elements/{id}/parameters": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["parameters"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/detected-elements/{id}/outline": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changeOutline"];
        post?: never;
        delete: operations["restoreOutline"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/clients/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_2"];
        put: operations["update_2"];
        post?: never;
        delete: operations["delete_1"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/work-items/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["item"];
        put: operations["update_3"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/validation-rules/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["validationRule"];
        put: operations["updateValidationRule"];
        post?: never;
        delete: operations["deleteValidationRule"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/takeoff-rules/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["takeoffRule"];
        put: operations["updateTakeoffRule"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/layer-block-mappings/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["mapping"];
        put: operations["updateMapping"];
        post?: never;
        delete: operations["deleteMapping"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/imports/{id}/rows/{rowId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["editRow"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/groups/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["group"];
        put: operations["renameGroup"];
        post?: never;
        delete: operations["deleteGroup"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/budget-suggestion-rules/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["suggestionRule"];
        put: operations["updateSuggestionRule"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/percentages": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["percentages"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-items/{id}/quantity": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["quantity"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-items/{id}/position": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["move"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-chapters/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateChapter"];
        post?: never;
        delete: operations["deleteChapter"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/me/password": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changePassword"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list"];
        put?: never;
        post: operations["create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/{id}/deactivate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["deactivate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/{id}/activate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["activate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/takeoffs/{id}/budget": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ofTakeoff"];
        put?: never;
        post: operations["generate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/takeoffs/{id}/approve": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["approve"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sheets/{id}/views": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addView"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/projects": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search"];
        put?: never;
        post: operations["create_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/projects/{projectId}/drawing-sets": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_1"];
        put?: never;
        post: operations["upload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/projects/{id}/deliver": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["deliver"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawings/{id}/sheets": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addSheet"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-views/{id}/elements": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["add"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/sheets/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirmSheets"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/process": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["process"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/process/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["cancelProcessing"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/inspect": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspect"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/elements/batch": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["correctBatch"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections/support-rows": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addSupportRow"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections/adjust": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["adjust"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections/added-lines": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addLine"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/clients": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search_1"];
        put?: never;
        post: operations["create_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/work-items": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search_2"];
        put?: never;
        post: operations["create_3"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/work-items/{id}/unit-costs": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["costs"];
        put?: never;
        post: operations["addCost"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/work-items/{id}/deactivate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["deactivate_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/work-items/{id}/activate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["activate_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/validation-rules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["validationRules"];
        put?: never;
        post: operations["createValidationRule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/layer-block-mappings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["mappings"];
        put?: never;
        post: operations["createMapping"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/imports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_2"];
        put?: never;
        post: operations["upload_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/imports/{id}/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirm"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/groups": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["groups"];
        put?: never;
        post: operations["createGroup"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/budget-suggestion-rules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["suggestionRules"];
        put?: never;
        post: operations["createSuggestionRule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/budget-suggestion-rules/{id}/deactivate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["deactivateSuggestionRule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/budget-suggestion-rules/{id}/activate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["activateSuggestionRule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/budget-parameters": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["parameters_1"];
        put?: never;
        post: operations["createParameters"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/pending-suggestions/{ruleId}/discard": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["discard"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/merge": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["merge"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/items": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addManual"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/chapters": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addChapter"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-items/{id}/split": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["split"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-items/{id}/exclude": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["exclude"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/refresh": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["refresh"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/logout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["logout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/login": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["login"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/drawings/retention": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["applyRetention"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/detected-elements/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["correct"];
        trace?: never;
    };
    "/api/takeoffs/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["sheet"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/takeoffs/{id}/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["takeoff"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/takeoff-items/{id}/elements": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["lineElements"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/takeoff-corrections/frequent": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["frequent"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/projects/{id}/history": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["history"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawings/{id}/svg": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["svg"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawings/{id}/layouts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["layouts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawings/{id}/layouts/{index}/svg": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["layoutSvg"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_3"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/takeoff": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["takeoffOfDrawingSet"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/sheets": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["sheets"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/process/status": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["processingStatus"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/height-suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["heightSuggestions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/floors-read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["floorsRead"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/elements": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["elements"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["corrections"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/changes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["changes"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/dashboard": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["dashboard"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/dashboard/projects": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["projects"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/dashboard/projects/{id}/movements": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["projectMovements"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/work-items/similar": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["similarItems"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/takeoff-rules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["takeoffRules"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/layer-block-mappings/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exportMappings"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/imports/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["preview"];
        put?: never;
        post?: never;
        delete: operations["delete_2"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/imports/{id}/rows": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["rows"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/element-types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["elementTypes"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/catalog/budget-parameters/current": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["currentParameters"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_4"];
        put?: never;
        post?: never;
        delete: operations["delete_3"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/summary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["summary"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budgets/{id}/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["budget"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["me"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/csrf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["csrf"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections/support-rows/{rowId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["deleteSupportRow"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/drawing-sets/{id}/corrections/added-lines/{lineId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["deleteLine"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-items/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["deleteManual"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/budget-exclusions/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["restore"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        UpdateUserRequest: {
            name: string;
            email: string;
            password?: string;
            role: "ADMINISTRATOR" | "ARCHITECT";
        };
        UserResponse: {
            id?: number;
            name?: string;
            email?: string;
            role?: "ADMINISTRATOR" | "ARCHITECT";
            active?: boolean;
        };
        LineWorkItemRequest: {
            workItemId: number;
        };
        Line: {
            id?: number;
            takeoffRuleId?: number;
            measure?: string;
            elementClass?: string;
            workItemId?: number;
            catalogCode?: string;
            workItemName?: string;
            unit?: string;
            quantity?: number;
            wasteApplied?: number;
            elementCount?: number;
            elementIds?: number[];
            calculatedQuantity?: number;
            removed?: boolean;
            addedTakeoffLineId?: number;
            corrected?: boolean;
        };
        Section: {
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            lines?: components["schemas"]["Line"][];
        };
        SheetAlert: {
            level?: "ERROR" | "WARNING";
            code?: string;
            message?: string;
            elementId?: number;
            takeoffRuleId?: number;
            validationRuleId?: number;
        };
        TakeoffSheet: {
            id?: number;
            drawingSetId?: number;
            version?: number;
            status?: "PENDING" | "APPROVED";
            approvedAt?: string;
            sections?: components["schemas"]["Section"][];
            alerts?: components["schemas"]["SheetAlert"][];
            pendingLines?: components["schemas"]["PendingLine"][];
        };
        PendingLine: {
            takeoffRuleId?: number;
            measure?: string;
            elementClass?: string;
            unit?: string;
            itemGroupCode?: string;
            quantity?: number;
            elementIds?: number[];
        };
        SheetRequest: {
            code?: string;
            name?: string;
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            confirmed?: boolean;
        };
        SheetDetails: {
            id?: number;
            code?: string;
            name?: string;
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            confirmed?: boolean;
            outline?: number[][];
            views?: components["schemas"]["ViewDetails"][];
        };
        ViewDetails: {
            id?: number;
            title?: string;
            role?: "PLAN" | "SECTION" | "ELEVATION" | "DETAIL" | "SCHEDULE_LEGEND" | "OTHER";
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            effectiveDiscipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            floorLevel?: string;
            floorLevelTo?: string;
            system?: "WATER" | "DRAINAGE" | "LIGHTING" | "OUTLETS" | "COMMUNICATIONS" | "GAS";
            scale?: string;
            confidence?: number;
            confirmed?: boolean;
            outline?: number[][];
            elementCount?: number;
        };
        OutlineRequest: {
            outline: number[][];
        };
        ProjectRequest: {
            clientId: number;
            name: string;
            type: "SINGLE_FAMILY" | "MULTI_FAMILY" | "REMODELING";
            floorCount?: number;
            responsibleUserId?: number;
        };
        ProjectResponse: {
            id?: number;
            name?: string;
            clientId?: number;
            clientName?: string;
            type?: "SINGLE_FAMILY" | "MULTI_FAMILY" | "REMODELING";
            floorCount?: number;
            status?: "IN_TAKEOFF" | "IN_BUDGET" | "DELIVERED";
            createdAt?: string;
            responsibleUserId?: number;
            responsibleName?: string;
        };
        UnitsRequest: {
            unit: string;
            scale: string;
        };
        DrawingDetails: {
            id?: number;
            fileName?: string;
            fileHash?: string;
            originalSize?: number;
            storedSize?: number;
            unit?: string;
            scale?: string;
            earlierCopies?: components["schemas"]["EarlierCopy"][];
            unitWarnings?: components["schemas"]["UnitWarning"][];
        };
        EarlierCopy: {
            drawingSetVersion?: number;
            fileName?: string;
        };
        UnitWarning: {
            code?: string;
            message?: string;
            suggestedUnit?: string;
            suggestedScale?: string;
        };
        ViewRequest: {
            title?: string;
            role: "PLAN" | "SECTION" | "ELEVATION" | "DETAIL" | "SCHEDULE_LEGEND" | "OTHER";
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            floorLevel?: string;
            floorLevelTo?: string;
            system?: "WATER" | "DRAINAGE" | "LIGHTING" | "OUTLETS" | "COMMUNICATIONS" | "GAS";
            scale?: string;
            confirmed?: boolean;
        };
        ViewParametersRequest: {
            elementClass?: string;
            height?: number;
            thickness?: number;
            floorLevel?: number;
        };
        UpdatedCount: {
            updated?: number;
        };
        RemoveRequest: {
            removed: boolean;
        };
        AlertChange: {
            level?: "ERROR" | "WARNING";
            code?: string;
            message?: string;
            elementId?: number;
        };
        CorrectedLine: {
            takeoffRuleId?: number;
            addedTakeoffLineId?: number;
            workItemId?: number;
            catalogCode?: string;
            workItemName?: string;
            unit?: string;
            before?: number;
            after?: number;
            costDelta?: number;
            removed?: boolean;
        };
        CorrectionResult: {
            saved?: boolean;
            lines?: components["schemas"]["CorrectedLine"][];
            costDelta?: number;
            costKnown?: boolean;
            newAlerts?: components["schemas"]["AlertChange"][];
            solvedAlerts?: components["schemas"]["AlertChange"][];
            errorsAfter?: number;
        };
        ElementWorkItemRequest: {
            takeoffRuleId: number;
            workItemId: number;
        };
        Alternative: {
            elementClass?: string;
            confidence?: number;
        };
        ChosenWorkItem: {
            takeoffRuleId?: number;
            workItemId?: number;
        };
        ElementDetails: {
            id?: number;
            drawingViewId?: number;
            elementClass?: string;
            proposedClass?: string;
            confidence?: number;
            reviewStatus?: "OK" | "REVIEW" | "DOUBTFUL" | "UNKNOWN";
            reviewed?: boolean;
            warning?: string;
            handles?: string[];
            outline?: number[][];
            proposedOutline?: number[][];
            baseQuantity?: number;
            baseUnit?: string;
            sourceLayer?: string;
            blockName?: string;
            alternatives?: components["schemas"]["Alternative"][];
            parameters?: components["schemas"]["Parameters"];
            chosenWorkItems?: components["schemas"]["ChosenWorkItem"][];
            unknownGroup?: string;
            elementTypeId?: number;
            typeProposed?: boolean;
            typeReason?: string;
            missingData?: string[];
        };
        Parameters: {
            height?: number;
            thickness?: number;
            floorLevel?: number;
        };
        ParametersRequest: {
            height?: number;
            thickness?: number;
            floorLevel?: number;
        };
        ClientRequest: {
            name: string;
            identityDocument: string;
            email?: string;
            phone?: string;
        };
        ClientResponse: {
            id?: number;
            name?: string;
            identityDocument?: string;
            email?: string;
            phone?: string;
        };
        WorkItemRequest: {
            groupId: number;
            internalCode?: string;
            catalogCode?: string;
            name: string;
            unit: string;
        };
        CurrentCost: {
            id?: number;
            date?: string;
            totalCost?: number;
        };
        WorkItemResponse: {
            id?: number;
            groupId?: number;
            groupCode?: string;
            internalCode?: string;
            catalogCode?: string;
            name?: string;
            unit?: string;
            active?: boolean;
            currentCost?: components["schemas"]["CurrentCost"];
        };
        ValidationRuleRequest: {
            description: string;
            evaluatedField: "ELEMENT_HEIGHT" | "ELEMENT_THICKNESS" | "ELEMENT_LENGTH" | "ELEMENT_WIDTH" | "ELEMENT_PLAN_AREA" | "ELEMENT_HEIGHT_TO_THICKNESS" | "ITEM_QUANTITY" | "ITEM_RATIO" | "BUILT_AREA_INDICATOR";
            operator: "GREATER_OR_EQUAL" | "LESS_OR_EQUAL" | "BETWEEN" | "EQUAL_TO";
            minValue?: number;
            maxValue?: number;
            expectedUnit?: string;
            applicableElement?: string;
            applicableProjectType?: "SINGLE_FAMILY" | "MULTI_FAMILY" | "REMODELING";
            alertLevel: "ERROR" | "WARNING";
            standardReference?: string;
            workItemId?: number;
            measure?: string;
            denominatorElement?: string;
            denominatorMeasure?: string;
        };
        ValidationRuleResponse: {
            id?: number;
            description?: string;
            evaluatedField?: "ELEMENT_HEIGHT" | "ELEMENT_THICKNESS" | "ELEMENT_LENGTH" | "ELEMENT_WIDTH" | "ELEMENT_PLAN_AREA" | "ELEMENT_HEIGHT_TO_THICKNESS" | "ITEM_QUANTITY" | "ITEM_RATIO" | "BUILT_AREA_INDICATOR";
            operator?: "GREATER_OR_EQUAL" | "LESS_OR_EQUAL" | "BETWEEN" | "EQUAL_TO";
            minValue?: number;
            maxValue?: number;
            expectedUnit?: string;
            applicableElement?: string;
            applicableProjectType?: "SINGLE_FAMILY" | "MULTI_FAMILY" | "REMODELING";
            alertLevel?: "ERROR" | "WARNING";
            standardReference?: string;
            workItemId?: number;
            measure?: string;
            denominatorElement?: string;
            denominatorMeasure?: string;
        };
        TakeoffRuleRequest: {
            defaultCatalogCode: string;
        };
        DefaultWorkItem: {
            id?: number;
            name?: string;
            unit?: string;
        };
        TakeoffRuleResponse: {
            id?: number;
            elementTypeId?: number;
            elementClass?: string;
            measure?: string;
            formula?: "PLAN_AREA_X_HEIGHT" | "PLAN_AREA" | "PERIMETER_X_HEIGHT" | "TWO_SIDES_LENGTH_X_HEIGHT" | "LENGTH_X_WIDTH_X_HEIGHT" | "BEAM_EXPOSED_SURFACE" | "WALL_AREA" | "WALL_TWO_FACES" | "OPENING_AREA" | "LENGTH" | "COUNT" | "STEEL_BY_RATIO";
            itemGroupCode?: string;
            unit?: string;
            defaultCatalogCode?: string;
            defaultWorkItem?: components["schemas"]["DefaultWorkItem"];
            ratio?: number;
            chapterCode?: string;
            sortOrder?: number;
            active?: boolean;
        };
        MappingRequest: {
            name: string;
            elementType: string;
            appliesTo: "LAYER" | "BLOCK" | "BOTH";
            workItemId?: number;
        };
        MappingResponse: {
            id?: number;
            name?: string;
            elementType?: string;
            appliesTo?: "LAYER" | "BLOCK" | "BOTH";
            workItemId?: number;
        };
        RowRequest: {
            code?: string;
            kind: "GROUP" | "WORK_ITEM";
            name?: string;
            unit?: string;
            totalCost?: number;
            laborCost?: number;
            materialsCost?: number;
            equipmentCost?: number;
            included?: boolean;
        };
        Issue: {
            level?: string;
            code?: string;
            message?: string;
        };
        RowResponse: {
            id?: number;
            rowNumber?: number;
            page?: number;
            rawCode?: string;
            code?: string;
            kind?: "GROUP" | "WORK_ITEM";
            name?: string;
            unit?: string;
            totalCost?: number;
            laborCost?: number;
            materialsCost?: number;
            equipmentCost?: number;
            included?: boolean;
            edited?: boolean;
            issues?: components["schemas"]["Issue"][];
            change?: "NEW" | "UPDATED" | "UNCHANGED";
            previousName?: string;
            previousUnit?: string;
            previousGroupCode?: string;
            previousTotalCost?: number;
            costChanged?: boolean;
            suggestedCode?: string;
        };
        RenameGroupRequest: {
            name: string;
        };
        GroupResponse: {
            id?: number;
            code?: string;
            name?: string;
            level?: number;
            parentCode?: string;
        };
        SuggestionRuleRequest: {
            description: string;
            source: "FOOTPRINT_AREA" | "BUILT_AREA" | "FOUNDATION_VOLUME" | "FOOTING_PLAN_AREA" | "OPENING_PERIMETER" | "TAKEOFF_RULE" | "MANUAL";
            sourceElementClass?: string;
            sourceMeasure?: string;
            factor: number;
            chapterCode: string;
            unit: string;
            defaultCatalogCode?: string;
            sortOrder?: number;
        };
        SuggestionRuleResponse: {
            id?: number;
            description?: string;
            source?: "FOOTPRINT_AREA" | "BUILT_AREA" | "FOUNDATION_VOLUME" | "FOOTING_PLAN_AREA" | "OPENING_PERIMETER" | "TAKEOFF_RULE" | "MANUAL";
            sourceElementClass?: string;
            sourceMeasure?: string;
            factor?: number;
            chapterCode?: string;
            unit?: string;
            defaultCatalogCode?: string;
            defaultWorkItem?: components["schemas"]["DefaultWorkItem"];
            sortOrder?: number;
            active?: boolean;
        };
        PercentagesRequest: {
            overheadPercentage: number;
            profitPercentage: number;
        };
        Alert: {
            level?: "ERROR" | "WARNING";
            code?: string;
            message?: string;
        };
        BudgetView: {
            id?: number;
            takeoffId?: number;
            version?: number;
            generatedAt?: string;
            overheadPercentage?: number;
            profitPercentage?: number;
            vatPercentage?: number;
            minProfitPercentage?: number;
            directCost?: number;
            overheadAmount?: number;
            profitAmount?: number;
            subtotal?: number;
            vatAmount?: number;
            total?: number;
            withinMargin?: boolean;
            chapters?: components["schemas"]["Chapter"][];
            exclusions?: components["schemas"]["Exclusion"][];
            pendingSuggestions?: components["schemas"]["PendingSuggestion"][];
            alerts?: components["schemas"]["Alert"][];
        };
        Chapter: {
            id?: number;
            number?: string;
            code?: string;
            name?: string;
            level?: number;
            sortOrder?: number;
            subtotal?: number;
            items?: components["schemas"]["Item"][];
        };
        Exclusion: {
            id?: number;
            takeoffItemId?: number;
            suggestionRuleId?: number;
            description?: string;
            reason?: string;
            excludedAt?: string;
        };
        Item: {
            id?: number;
            number?: string;
            workItemId?: number;
            catalogCode?: string;
            name?: string;
            unit?: string;
            quantity?: number;
            unitCost?: number;
            subtotal?: number;
            origin?: "TAKEOFF" | "SUGGESTED" | "MANUAL";
            takeoffItemIds?: number[];
            suggestionRuleId?: number;
        };
        PendingSuggestion: {
            suggestionRuleId?: number;
            description?: string;
            chapterCode?: string;
            unit?: string;
            quantity?: number;
            reason?: string;
        };
        QuantityRequest: {
            quantity: number;
        };
        MoveRequest: {
            chapterId: number;
            position: number;
        };
        ChapterRequest: {
            parentId?: number;
            code: string;
            name: string;
            sortOrder?: number;
        };
        PasswordRequest: {
            currentPassword: string;
            newPassword: string;
        };
        CreateUserRequest: {
            name: string;
            email: string;
            password: string;
            role: "ADMINISTRATOR" | "ARCHITECT";
        };
        NewViewRequest: {
            title?: string;
            role: "PLAN" | "SECTION" | "ELEVATION" | "DETAIL" | "SCHEDULE_LEGEND" | "OTHER";
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            floorLevel?: string;
            scale?: string;
            outline: number[][];
        };
        DrawingSetDetails: {
            id?: number;
            projectId?: number;
            version?: number;
            uploadedAt?: string;
            description?: string;
            drawings?: components["schemas"]["DrawingDetails"][];
        };
        NewSheetRequest: {
            code?: string;
            name?: string;
            discipline?: "ARCHITECTURE" | "STRUCTURES" | "ELECTRICAL" | "PLUMBING";
            outline: number[][];
        };
        NewElementRequest: {
            elementClass: string;
            outline: number[][];
            baseQuantity?: number;
            baseUnit?: string;
        };
        DrawingSheets: {
            drawingId?: number;
            fileName?: string;
            sheets?: components["schemas"]["SheetDetails"][];
        };
        ProcessRequest: {
            onlyKeptViews?: boolean;
        };
        ProcessingStatus: {
            jobId?: number;
            drawingSetId?: number;
            status?: string;
            phase?: string;
            totalFiles?: number;
            processedFiles?: number;
            errorMessage?: string;
            startedAt?: string;
            finishedAt?: string;
            takeoffId?: number;
            onlyKeptViews?: boolean;
            leftOutCandidates?: number;
            errorCode?: string;
        };
        DrawingInspection: {
            drawingId?: number;
            fileName?: string;
            dxfVersion?: string;
            entityCount?: number;
            declaredUnit?: string;
            detectedUnit?: string;
            unitSource?: string;
            suggestedScale?: string;
            widthM?: number;
            heightM?: number;
            confirmedUnit?: string;
            confirmedScale?: string;
            unitWarnings?: components["schemas"]["UnitWarning"][];
            sheets?: components["schemas"]["SheetDetails"][];
        };
        BatchRequest: {
            elementIds: number[];
            elementClass?: string;
            confirm?: boolean;
            height?: number;
            thickness?: number;
            floorLevel?: number;
            takeoffRuleId?: number;
            workItemId?: number;
            elementTypeId?: number;
            confirmType?: boolean;
        };
        SupportRowRequest: {
            takeoffRuleId?: number;
            addedTakeoffLineId?: number;
            workItemId?: number;
            description: string;
            times: number;
            length?: number;
            width?: number;
            height?: number;
            kgPerM?: number;
            deduction?: boolean;
        };
        AdjustRequest: {
            elementIds: number[];
            takeoffRuleId: number;
            excluded?: boolean;
            sides?: number[];
            faces?: number;
            ratio?: number;
            reset?: boolean;
        };
        AddedLineRequest: {
            workItemId: number;
            formula: "PLAN_AREA_X_HEIGHT" | "PLAN_AREA" | "PERIMETER_X_HEIGHT" | "TWO_SIDES_LENGTH_X_HEIGHT" | "LENGTH_X_WIDTH_X_HEIGHT" | "BEAM_EXPOSED_SURFACE" | "WALL_AREA" | "WALL_TWO_FACES" | "OPENING_AREA" | "LENGTH" | "COUNT" | "STEEL_BY_RATIO";
            ratio?: number;
            chapterCode?: string;
            elementIds?: number[];
        };
        CreatedWorkItem: {
            id?: number;
            groupId?: number;
            groupCode?: string;
            internalCode?: string;
            catalogCode?: string;
            name?: string;
            unit?: string;
            active?: boolean;
            currentCost?: components["schemas"]["CurrentCost"];
            similar?: components["schemas"]["SimilarWorkItem"][];
        };
        SimilarWorkItem: {
            id?: number;
            internalCode?: string;
            catalogCode?: string;
            name?: string;
            unit?: string;
            active?: boolean;
        };
        UnitCostRequest: {
            date: string;
            source?: string;
            laborCost: number;
            materialsCost: number;
            equipmentCost: number;
            totalCost?: number;
        };
        UnitCostResponse: {
            id?: number;
            catalogCode?: string;
            date?: string;
            source?: string;
            laborCost?: number;
            materialsCost?: number;
            equipmentCost?: number;
            totalCost?: number;
        };
        ImportResponse: {
            id?: number;
            fileName?: string;
            source?: string;
            costDate?: string;
            status?: "PREVIEW" | "CONFIRMED";
            pageCount?: number;
            createdAt?: string;
            confirmedAt?: string;
            result?: components["schemas"]["Result"];
        };
        PreviewResponse: {
            catalogImport?: components["schemas"]["ImportResponse"];
            summary?: components["schemas"]["Summary"];
        };
        Result: {
            createdGroups?: number;
            updatedGroups?: number;
            createdItems?: number;
            updatedItems?: number;
            createdCosts?: number;
        };
        Summary: {
            rowCount?: number;
            includedCount?: number;
            groupCount?: number;
            workItemCount?: number;
            errorCount?: number;
            warningCount?: number;
            newGroups?: number;
            newItems?: number;
            updatedItems?: number;
            costChanges?: number;
            earlierImportsOfTheSameFile?: number[];
        };
        GroupRequest: {
            code: string;
            name: string;
        };
        BudgetParameterRequest: {
            wastePercentage: number;
            overheadPercentage: number;
            profitPercentage: number;
            vatPercentage: number;
            minProfitPercentage: number;
            effectiveFrom?: string;
        };
        BudgetParameterResponse: {
            id?: number;
            wastePercentage?: number;
            overheadPercentage?: number;
            profitPercentage?: number;
            vatPercentage?: number;
            minProfitPercentage?: number;
            effectiveFrom?: string;
        };
        ExclusionRequest: {
            reason: string;
        };
        MergeRequest: {
            itemIds: number[];
        };
        ManualItemRequest: {
            chapterId: number;
            workItemId: number;
            quantity: number;
            position?: number;
        };
        LoginRequest: {
            email: string;
            password: string;
        };
        CorrectionRequest: {
            elementClass?: string;
            confirm?: boolean;
        };
        Contribution: {
            formula?: "PLAN_AREA_X_HEIGHT" | "PLAN_AREA" | "PERIMETER_X_HEIGHT" | "TWO_SIDES_LENGTH_X_HEIGHT" | "LENGTH_X_WIDTH_X_HEIGHT" | "BEAM_EXPOSED_SURFACE" | "WALL_AREA" | "WALL_TWO_FACES" | "OPENING_AREA" | "LENGTH" | "COUNT" | "STEEL_BY_RATIO";
            ratio?: number;
            unit?: string;
            length?: number;
            width?: number;
            height?: number;
            planArea?: number;
            perimeter?: number;
            openings?: number;
            volume?: number;
            quantity?: number;
        };
        LineElement: {
            id?: number;
            drawingViewId?: number;
            elementClass?: string;
            proposedClass?: string;
            confidence?: number;
            reviewStatus?: "OK" | "REVIEW" | "DOUBTFUL" | "UNKNOWN";
            reviewed?: boolean;
            warning?: string;
            handles?: string[];
            outline?: number[][];
            proposedOutline?: number[][];
            baseQuantity?: number;
            baseUnit?: string;
            sourceLayer?: string;
            blockName?: string;
            alternatives?: components["schemas"]["Alternative"][];
            parameters?: components["schemas"]["Parameters"];
            chosenWorkItems?: components["schemas"]["ChosenWorkItem"][];
            unknownGroup?: string;
            elementTypeId?: number;
            typeProposed?: boolean;
            typeReason?: string;
            missingData?: string[];
            contribution?: components["schemas"]["Contribution"];
        };
        FrequentCorrection: {
            takeoffRuleId?: number;
            elementClass?: string;
            measure?: string;
            kind?: string;
            elements?: number;
            drawingSets?: number;
        };
        PageResponseProjectResponse: {
            content?: components["schemas"]["ProjectResponse"][];
            page?: number;
            size?: number;
            totalElements?: number;
            totalPages?: number;
        };
        BudgetSummary: {
            id?: number;
            generatedAt?: string;
            directCost?: number;
            total?: number;
            withinMargin?: boolean;
        };
        DrawingFile: {
            drawingId?: number;
            fileName?: string;
            originalSize?: number;
            unit?: string;
            scale?: string;
        };
        ProjectHistory: {
            projectId?: number;
            versions?: components["schemas"]["Version"][];
        };
        TakeoffSummary: {
            id?: number;
            version?: number;
            status?: string;
            approvedAt?: string;
        };
        Version: {
            drawingSetId?: number;
            version?: number;
            uploadedAt?: string;
            description?: string;
            files?: components["schemas"]["DrawingFile"][];
            takeoff?: components["schemas"]["TakeoffSummary"];
            budget?: components["schemas"]["BudgetSummary"];
        };
        DrawingLayout: {
            index?: number;
            name?: string;
        };
        ViewHeightSuggestion: {
            drawingViewId?: number;
            sheetCode?: string;
            viewTitle?: string;
            floorLevel?: string;
            elementClass?: string;
            elements?: number;
            elementsWithoutHeight?: number;
            height?: number;
            thickness?: number;
            source?: string;
        };
        FloorRead: {
            sheetCode?: string;
            viewTitle?: string;
            floorLevel?: string;
            height?: number;
            evidence?: string;
        };
        AddedLineView: {
            id?: number;
            workItemId?: number;
            catalogCode?: string;
            workItemName?: string;
            unit?: string;
            formula?: "PLAN_AREA_X_HEIGHT" | "PLAN_AREA" | "PERIMETER_X_HEIGHT" | "TWO_SIDES_LENGTH_X_HEIGHT" | "LENGTH_X_WIDTH_X_HEIGHT" | "BEAM_EXPOSED_SURFACE" | "WALL_AREA" | "WALL_TWO_FACES" | "OPENING_AREA" | "LENGTH" | "COUNT" | "STEEL_BY_RATIO";
            ratio?: number;
            chapterCode?: string;
            elementIds?: number[];
            changedBy?: string;
            changedAt?: string;
        };
        AdjustmentView: {
            elementId?: number;
            takeoffRuleId?: number;
            excluded?: boolean;
            sides?: number[];
            faces?: number;
            ratio?: number;
            changedBy?: string;
            changedAt?: string;
        };
        Corrections: {
            adjustments?: components["schemas"]["AdjustmentView"][];
            removed?: components["schemas"]["RemovedView"][];
            addedLines?: components["schemas"]["AddedLineView"][];
            supportRows?: components["schemas"]["SupportRowView"][];
        };
        RemovedView: {
            takeoffRuleId?: number;
            changedBy?: string;
            changedAt?: string;
        };
        SupportRowView: {
            id?: number;
            takeoffRuleId?: number;
            addedTakeoffLineId?: number;
            workItemId?: number;
            description?: string;
            times?: number;
            length?: number;
            width?: number;
            height?: number;
            kgPerM?: number;
            deduction?: boolean;
            quantity?: number;
            changedBy?: string;
            changedAt?: string;
        };
        ChangedElement: {
            id?: number;
            previousElementId?: number;
            change?: string;
            elementClass?: string;
            sourceLayer?: string;
            handles?: string;
        };
        DrawingSetChanges: {
            drawingSetId?: number;
            previousDrawingSetId?: number;
            previousVersion?: number;
            unchanged?: number;
            modified?: number;
            added?: number;
            removed?: number;
            elements?: components["schemas"]["ChangedElement"][];
            lines?: components["schemas"]["LineChange"][];
            partial?: boolean;
        };
        LineChange: {
            takeoffRuleId?: number;
            measure?: string;
            elementClass?: string;
            workItemId?: number;
            catalogCode?: string;
            workItemName?: string;
            unit?: string;
            previousQuantity?: number;
            currentQuantity?: number;
            difference?: number;
        };
        Dashboard: {
            projects?: components["schemas"]["ProjectCounts"];
            pendingReview?: components["schemas"]["PendingReview"][];
            movements?: components["schemas"]["Movement"][];
        };
        Movement: {
            type?: string;
            at?: string;
            projectId?: number;
            projectName?: string;
            version?: number;
            amount?: number;
            source?: string;
            count?: number;
        };
        PendingReview: {
            projectId?: number;
            projectName?: string;
            clientName?: string;
            status?: string;
            drawingSetId?: number;
            drawingSetVersion?: number;
            pendingElements?: number;
        };
        ProjectCounts: {
            withoutDrawings?: number;
            inTakeoff?: number;
            inBudget?: number;
            delivered?: number;
        };
        ProjectSummary: {
            projectId?: number;
            versions?: number;
            latestDrawingSetId?: number;
            latestVersion?: number;
            takeoffId?: number;
            takeoffApproved?: boolean;
            pendingElements?: number;
            budgetId?: number;
            budgetTotal?: number;
            updatedAt?: string;
        };
        PageResponseClientResponse: {
            content?: components["schemas"]["ClientResponse"][];
            page?: number;
            size?: number;
            totalElements?: number;
            totalPages?: number;
        };
        PageResponseWorkItemResponse: {
            content?: components["schemas"]["WorkItemResponse"][];
            page?: number;
            size?: number;
            totalElements?: number;
            totalPages?: number;
        };
        PageResponseRowResponse: {
            content?: components["schemas"]["RowResponse"][];
            page?: number;
            size?: number;
            totalElements?: number;
            totalPages?: number;
        };
        ElementTypeResponse: {
            id?: number;
            code?: string;
            elementClass?: string;
            name?: string;
            isDefault?: boolean;
            sortOrder?: number;
        };
        Amounts: {
            labor?: number;
            materials?: number;
            equipment?: number;
            withoutBreakdown?: number;
            partial?: number;
        };
        BudgetFloorSummary: {
            budgetId?: number;
            directCost?: number;
            floors?: components["schemas"]["Floor"][];
            total?: components["schemas"]["Amounts"];
        };
        ChapterAmounts: {
            chapterId?: number;
            number?: string;
            code?: string;
            name?: string;
            amounts?: components["schemas"]["Amounts"];
        };
        Floor: {
            floorLevel?: string;
            chapters?: components["schemas"]["ChapterAmounts"][];
            total?: components["schemas"]["Amounts"];
        };
        CsrfToken: {
            parameterName?: string;
            token?: string;
            headerName?: string;
        };
        CsrfResponse: {
            headerName?: string;
            token?: string;
        };
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type $defs = Record<string, never>;
export interface operations {
    get: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    update: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateUserRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    chooseWorkItemForLine: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["LineWorkItemRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffSheet"];
                };
            };
        };
    };
    updateSheet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SheetRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SheetDetails"];
                };
            };
        };
    };
    removeSheet: {
        parameters: {
            query?: {
                withElements?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    changeSheetOutline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["OutlineRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SheetDetails"];
                };
            };
        };
    };
    get_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProjectResponse"];
                };
            };
        };
    };
    update_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ProjectRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProjectResponse"];
                };
            };
        };
    };
    delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    confirmUnits: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UnitsRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingDetails"];
                };
            };
        };
    };
    updateView: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ViewRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ViewDetails"];
                };
            };
        };
    };
    removeView: {
        parameters: {
            query?: {
                withElements?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    viewParameters: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ViewParametersRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UpdatedCount"];
                };
            };
        };
    };
    changeViewOutline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["OutlineRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ViewDetails"];
                };
            };
        };
    };
    remove: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
                ruleId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RemoveRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionResult"];
                };
            };
        };
    };
    chooseWorkItem: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ElementWorkItemRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"];
                };
            };
        };
    };
    parameters: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ParametersRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"];
                };
            };
        };
    };
    changeOutline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["OutlineRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"];
                };
            };
        };
    };
    restoreOutline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"];
                };
            };
        };
    };
    get_2: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClientResponse"];
                };
            };
        };
    };
    update_2: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ClientRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClientResponse"];
                };
            };
        };
    };
    delete_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    item: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemResponse"];
                };
            };
        };
    };
    update_3: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["WorkItemRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemResponse"];
                };
            };
        };
    };
    validationRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ValidationRuleResponse"];
                };
            };
        };
    };
    updateValidationRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ValidationRuleRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ValidationRuleResponse"];
                };
            };
        };
    };
    deleteValidationRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    takeoffRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffRuleResponse"];
                };
            };
        };
    };
    updateTakeoffRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TakeoffRuleRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffRuleResponse"];
                };
            };
        };
    };
    mapping: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MappingResponse"];
                };
            };
        };
    };
    updateMapping: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MappingRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MappingResponse"];
                };
            };
        };
    };
    deleteMapping: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    editRow: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                rowId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RowRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RowResponse"];
                };
            };
        };
    };
    group: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["GroupResponse"];
                };
            };
        };
    };
    renameGroup: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RenameGroupRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["GroupResponse"];
                };
            };
        };
    };
    deleteGroup: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    suggestionRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionRuleResponse"];
                };
            };
        };
    };
    updateSuggestionRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SuggestionRuleRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionRuleResponse"];
                };
            };
        };
    };
    percentages: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PercentagesRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    quantity: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["QuantityRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    move: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MoveRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    updateChapter: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ChapterRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    deleteChapter: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    changePassword: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PasswordRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    list: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"][];
                };
            };
        };
    };
    create: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateUserRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    deactivate: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    activate: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    ofTakeoff: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    generate: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    approve: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffSheet"];
                };
            };
        };
    };
    addView: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["NewViewRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ViewDetails"];
                };
            };
        };
    };
    search: {
        parameters: {
            query?: {
                clientId?: number;
                status?: "IN_TAKEOFF" | "IN_BUDGET" | "DELIVERED";
                q?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResponseProjectResponse"];
                };
            };
        };
    };
    create_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ProjectRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProjectResponse"];
                };
            };
        };
    };
    list_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                projectId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingSetDetails"][];
                };
            };
        };
    };
    upload: {
        parameters: {
            query?: {
                description?: string;
            };
            header?: never;
            path: {
                projectId: number;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "multipart/form-data": {
                    files: string[];
                };
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingSetDetails"];
                };
            };
        };
    };
    deliver: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProjectResponse"];
                };
            };
        };
    };
    addSheet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["NewSheetRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SheetDetails"];
                };
            };
        };
    };
    add: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["NewElementRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"];
                };
            };
        };
    };
    confirmSheets: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingSheets"][];
                };
            };
        };
    };
    process: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["ProcessRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProcessingStatus"];
                };
            };
        };
    };
    cancelProcessing: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProcessingStatus"];
                };
            };
        };
    };
    inspect: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingInspection"][];
                };
            };
        };
    };
    correctBatch: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["BatchRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"][];
                };
            };
        };
    };
    addSupportRow: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SupportRowRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionResult"];
                };
            };
        };
    };
    adjust: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AdjustRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionResult"];
                };
            };
        };
    };
    addLine: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AddedLineRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionResult"];
                };
            };
        };
    };
    search_1: {
        parameters: {
            query?: {
                q?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResponseClientResponse"];
                };
            };
        };
    };
    create_2: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ClientRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ClientResponse"];
                };
            };
        };
    };
    search_2: {
        parameters: {
            query?: {
                q?: string;
                groupCode?: string;
                active?: boolean;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResponseWorkItemResponse"];
                };
            };
        };
    };
    create_3: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["WorkItemRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CreatedWorkItem"];
                };
            };
        };
    };
    costs: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UnitCostResponse"][];
                };
            };
        };
    };
    addCost: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UnitCostRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UnitCostResponse"];
                };
            };
        };
    };
    deactivate_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemResponse"];
                };
            };
        };
    };
    activate_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemResponse"];
                };
            };
        };
    };
    validationRules: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ValidationRuleResponse"][];
                };
            };
        };
    };
    createValidationRule: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ValidationRuleRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ValidationRuleResponse"];
                };
            };
        };
    };
    mappings: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MappingResponse"][];
                };
            };
        };
    };
    createMapping: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MappingRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["MappingResponse"];
                };
            };
        };
    };
    list_2: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportResponse"][];
                };
            };
        };
    };
    upload_1: {
        parameters: {
            query?: {
                source?: string;
                costDate?: string;
                families?: string[];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: {
            content: {
                "multipart/form-data": {
                    file: string;
                };
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PreviewResponse"];
                };
            };
        };
    };
    confirm: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ImportResponse"];
                };
            };
        };
    };
    groups: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["GroupResponse"][];
                };
            };
        };
    };
    createGroup: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["GroupRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["GroupResponse"];
                };
            };
        };
    };
    suggestionRules: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionRuleResponse"][];
                };
            };
        };
    };
    createSuggestionRule: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SuggestionRuleRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionRuleResponse"];
                };
            };
        };
    };
    deactivateSuggestionRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionRuleResponse"];
                };
            };
        };
    };
    activateSuggestionRule: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SuggestionRuleResponse"];
                };
            };
        };
    };
    parameters_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetParameterResponse"][];
                };
            };
        };
    };
    createParameters: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["BudgetParameterRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetParameterResponse"];
                };
            };
        };
    };
    discard: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                ruleId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ExclusionRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    merge: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MergeRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    addManual: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ManualItemRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    addChapter: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ChapterRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    split: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    exclude: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ExclusionRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    refresh: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": Record<string, never>;
                };
            };
        };
    };
    logout: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    login: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["LoginRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    applyRetention: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Result"];
                };
            };
        };
    };
    correct: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CorrectionRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"];
                };
            };
        };
    };
    sheet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffSheet"];
                };
            };
        };
    };
    takeoff: {
        parameters: {
            query?: {
                format?: string;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": string;
                };
            };
        };
    };
    lineElements: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["LineElement"][];
                };
            };
        };
    };
    frequent: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["FrequentCorrection"][];
                };
            };
        };
    };
    history: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProjectHistory"];
                };
            };
        };
    };
    svg: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "image/svg+xml": string;
                };
            };
        };
    };
    layouts: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingLayout"][];
                };
            };
        };
    };
    layoutSvg: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                index: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "image/svg+xml": string;
                };
            };
        };
    };
    get_3: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingSetDetails"];
                };
            };
        };
    };
    takeoffOfDrawingSet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffSheet"];
                };
            };
        };
    };
    sheets: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingSheets"][];
                };
            };
        };
    };
    processingStatus: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProcessingStatus"];
                };
            };
        };
    };
    heightSuggestions: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ViewHeightSuggestion"][];
                };
            };
        };
    };
    floorsRead: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["FloorRead"][];
                };
            };
        };
    };
    elements: {
        parameters: {
            query?: {
                elementClass?: string;
                reviewStatus?: "OK" | "REVIEW" | "DOUBTFUL" | "UNKNOWN";
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementDetails"][];
                };
            };
        };
    };
    corrections: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Corrections"];
                };
            };
        };
    };
    changes: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DrawingSetChanges"];
                };
            };
        };
    };
    dashboard: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Dashboard"];
                };
            };
        };
    };
    projects: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ProjectSummary"][];
                };
            };
        };
    };
    projectMovements: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["Movement"][];
                };
            };
        };
    };
    similarItems: {
        parameters: {
            query: {
                name: string;
                unit: string;
                exceptId?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SimilarWorkItem"][];
                };
            };
        };
    };
    takeoffRules: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TakeoffRuleResponse"][];
                };
            };
        };
    };
    exportMappings: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/csv": string;
                };
            };
        };
    };
    preview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PreviewResponse"];
                };
            };
        };
    };
    delete_2: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    rows: {
        parameters: {
            query?: {
                filter?: "ALL" | "ERRORS" | "WARNINGS" | "EXCLUDED" | "CHANGES";
                q?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResponseRowResponse"];
                };
            };
        };
    };
    elementTypes: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ElementTypeResponse"][];
                };
            };
        };
    };
    currentParameters: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetParameterResponse"];
                };
            };
        };
    };
    get_4: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    delete_3: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    summary: {
        parameters: {
            query?: {
                by?: string;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetFloorSummary"];
                };
            };
        };
    };
    budget: {
        parameters: {
            query?: {
                format?: string;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": string;
                };
            };
        };
    };
    me: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserResponse"];
                };
            };
        };
    };
    csrf: {
        parameters: {
            query: {
                token: components["schemas"]["CsrfToken"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CsrfResponse"];
                };
            };
        };
    };
    deleteSupportRow: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
                rowId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionResult"];
                };
            };
        };
    };
    deleteLine: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
                lineId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionResult"];
                };
            };
        };
    };
    deleteManual: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
    restore: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BudgetView"];
                };
            };
        };
    };
}
