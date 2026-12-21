var automationFactoryModule = angular.module('automationFactory', []);

automationFactoryModule.factory('automationFactory', ['$http', function($http) {
    var base = '/automation';
    return {
        groups: function() { return $http.get(base + '/groups'); },
        schedules: function() { return $http.get(base + '/schedules'); },
        saveGroup: function(group) { return $http.post(base + '/groups', group); },
        deleteGroup: function(id) { return $http.delete(base + '/groups/' + encodeURIComponent(id)); },
        schedule: function(id) { return $http.get(base + '/groups/' + encodeURIComponent(id) + '/schedule'); },
        saveSchedule: function(id, schedule) { return $http.put(base + '/groups/' + encodeURIComponent(id) + '/schedule', schedule); },
        on: function(id) { return $http.post(base + '/groups/' + encodeURIComponent(id) + '/on'); },
        off: function(id) { return $http.post(base + '/groups/' + encodeURIComponent(id) + '/off'); },
        alerts: function(status) { return $http.get(base + '/alerts', {params: {status: status || ''}}); },
        acknowledge: function(id) { return $http.post(base + '/alerts/' + encodeURIComponent(id) + '/acknowledge'); },
        resolve: function(id) { return $http.post(base + '/alerts/' + encodeURIComponent(id) + '/resolve'); }
    };
}]);
