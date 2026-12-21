describe('automationControllers', function() {
    var $scope, $rootScope, $controller, $httpBackend;
    var mockDcuFactory, mockInform;

    beforeEach(module('inform'));
    beforeEach(module('automationControllers'));
    beforeEach(module('automationFactory'));

    beforeEach(inject(function(_$rootScope_, _$controller_, _$httpBackend_) {
        $rootScope = _$rootScope_; $scope = $rootScope.$new();
        $controller = _$controller_; $httpBackend = _$httpBackend_;
        mockDcuFactory = {getAllHandShake: jasmine.createSpy('getAllHandShake').and.returnValue({then: function(cb) { cb({data: []}); return {catch: function(){}}; }})};
        mockInform = {add: jasmine.createSpy('inform.add')};
        $httpBackend.whenGET('/automation/groups').respond([]);
        $httpBackend.whenGET('/automation/schedules').respond([]);
        $httpBackend.whenGET('/automation/alerts?status=OPEN').respond([]);
        $controller('automationControllers', {$scope: $scope, dcuFactory: mockDcuFactory, inform: mockInform});
        $httpBackend.flush();
    }));

    it('starts with an independent enabled schedule configuration', function() {
        expect($scope.schedule.enabled).toBe(true);
        expect($scope.schedule.daysOfWeek).toBe('1,2,3,4,5,6,7');
    });

    it('loads DCUs with the required privilege filters', function() {
        $rootScope.privilege = {district: 'Guntur', mandal: 'Tenali', gp: 'GP1'};
        $controller('automationControllers', {$scope: $rootScope.$new(), dcuFactory: mockDcuFactory, inform: mockInform});
        expect(mockDcuFactory.getAllHandShake).toHaveBeenCalledWith('?district=Guntur&mandal=Tenali&gp=GP1');
    });

    it('adds and removes DCUs from a group draft', function() {
        $scope.addDcu({gateway_serial_number: 'DCU-1'});
        expect($scope.group.members.length).toBe(1);
        $scope.removeMember(0);
        expect($scope.group.members.length).toBe(0);
    });

    it('allows existing DCUs identified by legacy serial_number', function() {
        var dcu = {id: 'legacy-id', serial_number: 'LEGACY-DCU-1'};
        expect($scope.isAvailableDcu(dcu)).toBe(true);
        $scope.addDcu(dcu);
        expect($scope.group.members[0].dcuSerialNumber).toBe('LEGACY-DCU-1');
        expect($scope.dcuLabel(dcu)).toBe('LEGACY-DCU-1');
    });

    it('shows the CSA DCU name while retaining the protocol serial', function() {
        var dcu = {name: 'CSA0001', gateway_serial_number: '1903SO1P1C000001'};
        expect($scope.dcuLabel(dcu)).toBe('CSA0001');
        $scope.addDcu(dcu);
        expect($scope.group.members[0].dcuName).toBe('CSA0001');
        expect($scope.group.members[0].dcuSerialNumber).toBe('1903SO1P1C000001');
    });

    it('bulk adds multiple available DCUs to a group', function() {
        $scope.bulkAddDcus([
            {name: 'CSA0002', gateway_serial_number: 'DCU-2'},
            {name: 'CSA0003', gateway_serial_number: 'DCU-3'}
        ]);
        expect($scope.group.members.length).toBe(2);
        expect($scope.group.members[0].dcuName).toBe('CSA0002');
        expect($scope.selectedDcus.length).toBe(0);
    });

    it('skips DCUs already assigned to another group during bulk add', function() {
        $scope.groups = [{id: 'other', members: [{dcuSerialNumber: 'DCU-3'}]}];
        $scope.bulkAddDcus([
            {name: 'CSA0002', gateway_serial_number: 'DCU-2'},
            {name: 'CSA0003', gateway_serial_number: 'DCU-3'}
        ]);
        expect($scope.group.members.length).toBe(1);
        expect($scope.group.members[0].dcuSerialNumber).toBe('DCU-2');
    });

    it('opens a group settings view, saves its schedule, and returns to groups', function() {
        var group = {id: 'g1', name: 'Night group', members: []};
        $httpBackend.expectGET('/automation/groups/g1/schedule').respond({enabled: false, onTime: '18:30', offTime: '05:45'});

        $scope.selectGroup(group);
        $httpBackend.flush();

        expect($scope.view).toBe('schedule');
        expect($scope.selectedGroup.id).toBe('g1');
        expect($scope.schedule.enabled).toBe(false);
        expect(angular.isDate($scope.schedule.onTime)).toBe(true);
        $scope.schedule.timezone = 'Asia/Kolkata';
        $httpBackend.expectPUT('/automation/groups/g1/schedule', function(body) {
            var payload = angular.fromJson(body);
            return payload.groupId === 'g1' && payload.enabled === false && payload.onTime === '18:30' && payload.offTime === '05:45';
        }).respond({code: 200});
        $scope.saveSchedule();
        $httpBackend.flush();

        $scope.backToGroups();
        expect($scope.view).toBe('groups');
        expect($scope.selectedGroup).toBe(null);
        expect($scope.group.name).toBe('');
        expect($scope.schedule.timezone).toBe('Asia/Kolkata');
    });

    it('toggles a configured group schedule from the overview table', function() {
        var group = {id: 'g2', name: 'Road group', schedule: {groupId: 'g2', enabled: true, onTime: '18:30', offTime: '05:45'}, scheduleEnabled: true};
        $httpBackend.expectPUT('/automation/groups/g2/schedule', function(body) {
            return angular.fromJson(body).enabled === false;
        }).respond({code: 200, groupId: 'g2', enabled: false, onTime: '18:30', offTime: '05:45'});

        $scope.toggleSchedule(group);
        $httpBackend.flush();

        expect(group.scheduleEnabled).toBe(false);
    });

    it('queues immediate commands for the group selected from the table', function() {
        spyOn(window, 'confirm').and.returnValue(true);
        $httpBackend.expectPOST('/automation/groups/g3/on').respond({code: 202});
        $scope.instant({id: 'g3'}, 'ON');
        $httpBackend.flush();
    });

    it('opens the alert popup for only the selected group', function() {
        $scope.alerts = [{id: 'a1', groupId: 'g4'}, {id: 'a2', groupId: 'g5'}];
        var group = {id: 'g4', name: 'Alert group'};
        $scope.openGroupAlerts(group);
        expect($scope.alertGroup).toBe(group);
        expect($scope.groupAlerts('g4').length).toBe(1);
        $scope.closeGroupAlerts();
        expect($scope.alertGroup).toBe(null);
    });
});
