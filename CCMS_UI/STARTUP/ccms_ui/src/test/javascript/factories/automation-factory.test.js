describe('automationFactory', function() {
    var automationFactory, $httpBackend;

    beforeEach(module('automationFactory'));
    beforeEach(inject(function(_automationFactory_, _$httpBackend_) {
        automationFactory = _automationFactory_;
        $httpBackend = _$httpBackend_;
    }));

    afterEach(function() {
        $httpBackend.verifyNoOutstandingExpectation();
        $httpBackend.verifyNoOutstandingRequest();
    });

    it('loads automation groups', function() {
        $httpBackend.expectGET('/automation/groups').respond([]);
        automationFactory.groups();
        $httpBackend.flush();
    });

    it('loads all schedules for the group table', function() {
        $httpBackend.expectGET('/automation/schedules').respond([]);
        automationFactory.schedules();
        $httpBackend.flush();
    });

    it('queues an instant group ON without changing the schedule', function() {
        $httpBackend.expectPOST('/automation/groups/g1/on').respond({code: 202});
        automationFactory.on('g1');
        $httpBackend.flush();
    });

    it('deletes a group', function() {
        $httpBackend.expectDELETE('/automation/groups/g1').respond({code: 200});
        automationFactory.deleteGroup('g1');
        $httpBackend.flush();
    });

    it('loads open alerts with a status filter', function() {
        $httpBackend.expectGET('/automation/alerts?status=OPEN').respond([]);
        automationFactory.alerts('OPEN');
        $httpBackend.flush();
    });
});
